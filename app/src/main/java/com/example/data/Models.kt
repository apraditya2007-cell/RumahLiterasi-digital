package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.security.MessageDigest

const val ADMIN_EMAIL = "apraditya2007@gmail.com"
const val LOAN_DURATION_DAYS = 30L
const val DAY_MILLIS = 86_400_000L
const val LOAN_DURATION_MILLIS = LOAN_DURATION_DAYS * DAY_MILLIS

@Keep
@IgnoreExtraProperties
data class LibraryFolder(
    @DocumentId val id: String = "",
    val nama: String = "",
    val urutan: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LibraryBook(
    @DocumentId val id: String = "",
    val judul: String = "",
    val penulis: String = "",
    val kategori: String = "",
    val stok: Long = 0L,
    val lastLoanId: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LibraryLoan(
    @DocumentId val id: String = "",
    val bookId: String = "",
    val bookTitle: String = "",
    val anggota: String = "",
    val anggotaKey: String = "",
    val createdByUid: String = "",
    @ServerTimestamp val pinjam: Timestamp? = null,
    val jatuhTempo: Timestamp? = null,
    val kembali: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MemberBlock(
    @DocumentId val id: String = "",
    val anggotaKey: String = "",
    val anggota: String = "",
    val blockedUntilMillis: Long = 0L,
    val updatedByUid: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class SeedBookSpec(
    val id: String,
    val judul: String,
    val penulis: String,
    val kategori: String,
    val stok: Long
)

data class SeedFolderSpec(
    val id: String,
    val nama: String,
    val urutan: Long
)

object SeedData {
    val folders = listOf(
        SeedFolderSpec("folder_novel", "Novel", 0L),
        SeedFolderSpec("folder_teknologi", "Teknologi", 1L),
        SeedFolderSpec("folder_pengembangan_diri", "Pengembangan Diri", 2L),
        SeedFolderSpec("folder_sejarah", "Sejarah", 3L)
    )

    val books = listOf(
        SeedBookSpec("book_1", "Laskar Pelangi", "Andrea Hirata", "Novel", 3L),
        SeedBookSpec("book_2", "Bumi Manusia", "Pramoedya Ananta Toer", "Novel", 2L),
        SeedBookSpec("book_3", "Algoritma dan Pemrograman", "Rinaldi Munir", "Teknologi", 4L),
        SeedBookSpec("book_4", "Basis Data", "Abdul Kadir", "Teknologi", 2L),
        SeedBookSpec("book_5", "Sistem Informasi Manajemen", "Jogiyanto", "Teknologi", 3L),
        SeedBookSpec("book_6", "Atomic Habits", "James Clear", "Pengembangan Diri", 2L),
        SeedBookSpec("book_7", "Sapiens", "Yuval Noah Harari", "Sejarah", 1L),
        SeedBookSpec("book_8", "Filosofi Teras", "Henry Manampiring", "Pengembangan Diri", 3L)
    )
}

fun normalizeMemberKey(name: String): String = name.trim().lowercase()

fun memberBlockDocId(memberKey: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(memberKey.toByteArray(Charsets.UTF_8))
    val hex = digest.joinToString("") { "%02x".format(it) }.take(24)
    return "m_$hex"
}
