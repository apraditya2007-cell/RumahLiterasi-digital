package com.example.data

import android.content.Context
import com.example.R
import com.example.auth.isVerifiedAdmin
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Date

sealed interface ReturnOutcome {
    data object OnTime : ReturnOutcome
    data class Late(val blockedUntilMillis: Long) : ReturnOutcome
}

class LibraryRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("Silakan masuk dengan Google terlebih dahulu.")
    }

    private fun requireVerifiedAdmin(): String {
        val user = auth.currentUser
        if (!user.isVerifiedAdmin()) {
            throw IllegalStateException("Hanya admin terverifikasi yang memiliki akses ini.")
        }
        return user!!.uid
    }

    fun observeFolders(): Flow<List<LibraryFolder>> =
        db.collection("folders")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    LibraryFolder::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedWith(compareBy<LibraryFolder> { it.urutan }.thenBy { it.nama.lowercase() })
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val exceptionToLog = firestoreError ?: (error as? Exception)
                if (exceptionToLog != null) {
                    handleFirestoreError(exceptionToLog, OperationType.LIST, "folders")
                }
                throw error
            }

    fun observeBooks(): Flow<List<LibraryBook>> =
        db.collection("books")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    LibraryBook::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedBy { it.judul.lowercase() }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val exceptionToLog = firestoreError ?: (error as? Exception)
                if (exceptionToLog != null) {
                    handleFirestoreError(exceptionToLog, OperationType.LIST, "books")
                }
                throw error
            }

    fun observeLoans(expectedUid: String): Flow<List<LibraryLoan>> =
        db.collection("loans")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    LibraryLoan::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedByDescending { it.pinjam ?: Timestamp(0, 0) }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val exceptionToLog = firestoreError ?: (error as? Exception)
                if (exceptionToLog != null && auth.currentUser?.uid == expectedUid) {
                    handleFirestoreError(exceptionToLog, OperationType.LIST, "loans")
                }
                throw error
            }

    fun observeBlocks(expectedUid: String): Flow<List<MemberBlock>> =
        db.collection("blocks")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    MemberBlock::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val exceptionToLog = firestoreError ?: (error as? Exception)
                if (exceptionToLog != null && auth.currentUser?.uid == expectedUid) {
                    handleFirestoreError(exceptionToLog, OperationType.LIST, "blocks")
                }
                throw error
            }

    suspend fun borrowBook(book: LibraryBook, memberName: String): Result<Long> {
        val cleanName = memberName.trim()
        val memberKey = normalizeMemberKey(cleanName)
        val path = "books/${book.id}"
        return try {
            val uid = requireUserId()
            require(book.id.isNotBlank()) { "ID buku tidak valid." }
            require(cleanName.isNotEmpty() && cleanName.length <= 100) { "Nama anggota tidak valid." }

            val nowMillis = System.currentTimeMillis()
            val dueMillis = nowMillis + LOAN_DURATION_MILLIS
            val dueTimestamp = Timestamp(Date(dueMillis))

            val bookRef = db.collection("books").document(book.id)
            val loanRef = db.collection("loans").document()

            db.runTransaction { transaction ->
                val bookSnap = transaction.get(bookRef)
                val currentStok = bookSnap.getLong("stok") ?: 0L
                if (currentStok <= 0L) {
                    throw IllegalStateException("Stok buku habis.")
                }

                val loanPayload = mapOf(
                    "bookId" to book.id,
                    "bookTitle" to (bookSnap.getString("judul") ?: book.judul),
                    "anggota" to cleanName,
                    "anggotaKey" to memberKey,
                    "createdByUid" to uid,
                    "pinjam" to FieldValue.serverTimestamp(),
                    "jatuhTempo" to dueTimestamp,
                    "updatedAt" to FieldValue.serverTimestamp()
                )

                transaction.set(loanRef, loanPayload)
                transaction.update(
                    bookRef,
                    mapOf(
                        "stok" to currentStok - 1L,
                        "lastLoanId" to loanRef.id,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()

            Result.success(dueMillis)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun returnBook(loan: LibraryLoan): Result<ReturnOutcome> {
        val path = "loans/${loan.id}"
        return try {
            val uid = requireUserId()
            require(loan.id.isNotBlank() && loan.bookId.isNotBlank()) { "Data peminjaman tidak valid." }

            val loanRef = db.collection("loans").document(loan.id)
            val bookRef = db.collection("books").document(loan.bookId)
            val blockId = memberBlockDocId(loan.anggotaKey)
            val blockRef = db.collection("blocks").document(blockId)

            val nowMillis = System.currentTimeMillis()
            val dueMillis = loan.jatuhTempo?.toDate()?.time ?: nowMillis
            val isLate = nowMillis > dueMillis
            val blockedUntilMillis = nowMillis + LOAN_DURATION_MILLIS

            db.runTransaction { transaction ->
                val loanSnap = transaction.get(loanRef)
                if (!loanSnap.exists()) {
                    throw IllegalStateException("Data peminjaman tidak ditemukan.")
                }
                if (loanSnap.getTimestamp("kembali") != null) {
                    throw IllegalStateException("Buku ini sudah dikembalikan.")
                }
                val bookSnap = transaction.get(bookRef)
                val currentStok = bookSnap.getLong("stok") ?: 0L

                transaction.update(
                    loanRef,
                    mapOf(
                        "kembali" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                if (bookSnap.exists()) {
                    transaction.update(
                        bookRef,
                        mapOf(
                            "stok" to currentStok + 1L,
                            "lastLoanId" to loan.id,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                if (isLate) {
                    transaction.set(
                        blockRef,
                        mapOf(
                            "anggotaKey" to loan.anggotaKey,
                            "anggota" to loan.anggota,
                            "blockedUntilMillis" to blockedUntilMillis,
                            "updatedByUid" to uid,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }.await()

            Result.success(if (isLate) ReturnOutcome.Late(blockedUntilMillis) else ReturnOutcome.OnTime)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun addFolder(name: String, nextOrder: Long): Result<Unit> {
        val cleanName = name.trim()
        val path = "folders"
        return try {
            requireVerifiedAdmin()
            require(cleanName.isNotEmpty() && cleanName.length <= 100) { "Nama folder tidak valid." }
            val docRef = db.collection("folders").document()
            docRef.set(
                mapOf(
                    "nama" to cleanName,
                    "urutan" to nextOrder,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun renameFolder(
        folder: LibraryFolder,
        newName: String,
        booksToMove: List<LibraryBook>
    ): Result<Unit> {
        val cleanNewName = newName.trim()
        val path = "folders/${folder.id}"
        return try {
            requireVerifiedAdmin()
            require(folder.id.isNotBlank()) { "ID folder tidak valid." }
            require(cleanNewName.isNotEmpty() && cleanNewName.length <= 100) { "Nama folder tidak valid." }

            val batch = db.batch()
            val folderRef = db.collection("folders").document(folder.id)
            batch.update(
                folderRef,
                mapOf(
                    "nama" to cleanNewName,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            booksToMove.forEach { book ->
                if (book.id.isNotBlank()) {
                    batch.update(
                        db.collection("books").document(book.id),
                        mapOf(
                            "kategori" to cleanNewName,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun addBook(
        judul: String,
        penulis: String,
        kategori: String,
        stok: Long
    ): Result<Unit> {
        val cleanJudul = judul.trim()
        val cleanPenulis = penulis.trim()
        val cleanKategori = kategori.trim()
        val path = "books"
        return try {
            requireVerifiedAdmin()
            require(cleanJudul.isNotEmpty() && cleanJudul.length <= 200) { "Judul wajib diisi." }
            require(cleanPenulis.isNotEmpty() && cleanPenulis.length <= 150) { "Penulis wajib diisi." }
            require(cleanKategori.isNotEmpty() && cleanKategori.length <= 100) { "Folder wajib dipilih." }
            require(stok in 1L..10000L) { "Stok minimal 1." }

            val docRef = db.collection("books").document()
            docRef.set(
                mapOf(
                    "judul" to cleanJudul,
                    "penulis" to cleanPenulis,
                    "kategori" to cleanKategori,
                    "stok" to stok,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteBook(bookId: String): Result<Unit> {
        val path = "books/$bookId"
        return try {
            requireVerifiedAdmin()
            require(bookId.isNotBlank()) { "ID buku tidak valid." }
            db.collection("books").document(bookId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun seedInitialData(resetExisting: Boolean): Result<Unit> {
        val path = "seed"
        return try {
            requireVerifiedAdmin()

            if (resetExisting) {
                val collectionsToClear = listOf("loans", "blocks", "books", "folders")
                for (col in collectionsToClear) {
                    val docs = db.collection(col).get().await().documents
                    docs.chunked(400).forEach { chunk ->
                        val deleteBatch = db.batch()
                        chunk.forEach { deleteBatch.delete(it.reference) }
                        deleteBatch.commit().await()
                    }
                }
            }

            val seedBatch = db.batch()
            SeedData.folders.forEach { folder ->
                val ref = db.collection("folders").document(folder.id)
                seedBatch.set(
                    ref,
                    mapOf(
                        "nama" to folder.nama,
                        "urutan" to folder.urutan,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            SeedData.books.forEach { book ->
                val ref = db.collection("books").document(book.id)
                seedBatch.set(
                    ref,
                    mapOf(
                        "judul" to book.judul,
                        "penulis" to book.penulis,
                        "kategori" to book.kategori,
                        "stok" to book.stok,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            seedBatch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }
}
