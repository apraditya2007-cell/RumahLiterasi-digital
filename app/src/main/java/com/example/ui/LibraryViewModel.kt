package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.DAY_MILLIS
import com.example.data.LibraryBook
import com.example.data.LibraryFolder
import com.example.data.LibraryLoan
import com.example.data.LibraryRepository
import com.example.data.MemberBlock
import com.example.data.ReturnOutcome
import com.example.data.normalizeMemberKey
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar

enum class LibraryTab(val label: String) {
    KATALOG("Katalog"),
    PEMINJAMAN_AKTIF("Peminjaman Aktif"),
    RIWAYAT("Riwayat"),
    ADMIN("Admin")
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

private val INDONESIAN_MONTHS = arrayOf(
    "Jan", "Feb", "Mar", "Apr", "Mei", "Jun",
    "Jul", "Agu", "Sep", "Okt", "Nov", "Des"
)

fun formatIndonesianDate(millis: Long): String {
    val cal = Calendar.getInstance().apply { timeInMillis = millis }
    val day = cal.get(Calendar.DAY_OF_MONTH)
    val month = INDONESIAN_MONTHS[cal.get(Calendar.MONTH)]
    val year = cal.get(Calendar.YEAR)
    return "$day $month $year"
}

fun calculateOverdueDays(dueMillis: Long, nowMillis: Long = System.currentTimeMillis()): Long {
    if (nowMillis <= dueMillis) return 0L
    val diff = nowMillis - dueMillis
    return maxOf(1L, (diff + DAY_MILLIS - 1L) / DAY_MILLIS)
}

class LibraryViewModel(
    private val repository: LibraryRepository,
    val currentUserId: String?,
    val isAdmin: Boolean
) : ViewModel() {

    private val _selectedTab = MutableStateFlow(LibraryTab.KATALOG)
    val selectedTab: StateFlow<LibraryTab> = _selectedTab.asStateFlow()

    private val _memberName = MutableStateFlow("")
    val memberName: StateFlow<String> = _memberName.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _openedFolder = MutableStateFlow<String?>(null)
    val openedFolder: StateFlow<String?> = _openedFolder.asStateFlow()

    private val _pendingDeleteBookId = MutableStateFlow<String?>(null)
    val pendingDeleteBookId: StateFlow<String?> = _pendingDeleteBookId.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _toastMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toastMessages = _toastMessages.asSharedFlow()

    private var autoSeedAttempted = false

    val foldersState: StateFlow<UiState<List<LibraryFolder>>> =
        repository.observeFolders().toUiStateFlow("folders", emptyList())

    val booksState: StateFlow<UiState<List<LibraryBook>>> =
        repository.observeBooks().toUiStateFlow("books", emptyList())

    val loansState: StateFlow<UiState<List<LibraryLoan>>> =
        if (!currentUserId.isNullOrBlank()) {
            repository.observeLoans(currentUserId).toUiStateFlow("loans", emptyList())
        } else {
            MutableStateFlow(UiState.Success(emptyList()))
        }

    val blocksState: StateFlow<UiState<List<MemberBlock>>> =
        if (!currentUserId.isNullOrBlank()) {
            repository.observeBlocks(currentUserId).toUiStateFlow("blocks", emptyList())
        } else {
            MutableStateFlow(UiState.Success(emptyList()))
        }

    init {
        if (isAdmin) {
            viewModelScope.launch {
                combine(foldersState, booksState) { f, b -> f to b }.collect { (fState, bState) ->
                    if (!autoSeedAttempted &&
                        fState is UiState.Success &&
                        bState is UiState.Success &&
                        fState.data.isEmpty() &&
                        bState.data.isEmpty()
                    ) {
                        autoSeedAttempted = true
                        repository.seedInitialData(resetExisting = false)
                    }
                }
            }
        }
    }

    private fun <T> Flow<T>.toUiStateFlow(label: String, defaultValue: T): StateFlow<UiState<T>> {
        return this
            .map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing $label", rootError)
                emit(UiState.Error(rootError.localizedMessage ?: "Gagal memuat data $label"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )
    }

    fun selectTab(tab: LibraryTab) {
        if (tab == LibraryTab.ADMIN && !isAdmin) return
        _pendingDeleteBookId.value = null
        _selectedTab.value = tab
    }

    fun updateMemberName(name: String) {
        _memberName.value = name
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
        _pendingDeleteBookId.value = null
    }

    fun openFolder(folderName: String) {
        _openedFolder.value = folderName
        _pendingDeleteBookId.value = null
    }

    fun closeFolder() {
        _openedFolder.value = null
        _pendingDeleteBookId.value = null
    }

    fun showToast(message: String) {
        _toastMessages.tryEmit(message)
    }

    fun borrowBook(book: LibraryBook) {
        if (currentUserId.isNullOrBlank()) {
            showToast("Silakan masuk dengan Google terlebih dahulu untuk meminjam buku")
            return
        }
        val cleanName = _memberName.value.trim()
        if (cleanName.isEmpty()) {
            showToast("Isi nama anggota dulu")
            return
        }
        if (book.stok <= 0L) {
            showToast("Stok buku sedang habis")
            return
        }

        val memberKey = normalizeMemberKey(cleanName)
        val nowMillis = System.currentTimeMillis()

        val activeBlocks = (blocksState.value as? UiState.Success)?.data.orEmpty()
        val memberBlock = activeBlocks.firstOrNull {
            it.anggotaKey == memberKey && it.blockedUntilMillis > nowMillis
        }
        if (memberBlock != null) {
            showToast("Anggota sedang diblokir hingga ${formatIndonesianDate(memberBlock.blockedUntilMillis)}")
            return
        }

        val allLoans = (loansState.value as? UiState.Success)?.data.orEmpty()
        val hasOverdueLoan = allLoans.any { loan ->
            loan.kembali == null &&
                loan.anggotaKey == memberKey &&
                (loan.jatuhTempo?.toDate()?.time ?: Long.MAX_VALUE) < nowMillis
        }
        if (hasOverdueLoan) {
            showToast("Anggota masih memegang buku yang sudah lewat jatuh tempo")
            return
        }

        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.borrowBook(book, cleanName)
            _isBusy.value = false
            result.onSuccess { dueMillis ->
                showToast("Berhasil meminjam! Jatuh tempo: ${formatIndonesianDate(dueMillis)}")
            }.onFailure { err ->
                showToast(err.localizedMessage ?: "Gagal meminjam buku")
            }
        }
    }

    fun returnBook(loan: LibraryLoan) {
        if (currentUserId.isNullOrBlank()) {
            showToast("Silakan masuk dengan Google terlebih dahulu")
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.returnBook(loan)
            _isBusy.value = false
            result.onSuccess { outcome ->
                when (outcome) {
                    ReturnOutcome.OnTime -> showToast("Dikembalikan tepat waktu")
                    is ReturnOutcome.Late -> showToast(
                        "Terlambat! Anggota tidak dapat meminjam hingga ${formatIndonesianDate(outcome.blockedUntilMillis)}"
                    )
                }
            }.onFailure { err ->
                showToast(err.localizedMessage ?: "Gagal mengembalikan buku")
            }
        }
    }

    fun onDeleteBookClicked(book: LibraryBook) {
        if (!isAdmin) return
        val allLoans = (loansState.value as? UiState.Success)?.data.orEmpty()
        val isCurrentlyBorrowed = allLoans.any { it.kembali == null && it.bookId == book.id }
        if (isCurrentlyBorrowed) {
            _pendingDeleteBookId.value = null
            showToast("Buku sedang dipinjam dan tidak dapat dihapus")
            return
        }

        if (_pendingDeleteBookId.value != book.id) {
            _pendingDeleteBookId.value = book.id
            showToast("Klik sekali lagi pada \"Yakin hapus?\" untuk menghapus \"${book.judul}\"")
            return
        }

        _pendingDeleteBookId.value = null
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.deleteBook(book.id)
            _isBusy.value = false
            result.onSuccess {
                showToast("Buku \"${book.judul}\" dihapus")
            }.onFailure { err ->
                showToast(err.localizedMessage ?: "Gagal menghapus buku")
            }
        }
    }

    fun addFolder(name: String, onSuccessClear: () -> Unit) {
        if (!isAdmin) return
        val cleanName = name.trim()
        if (cleanName.isEmpty()) {
            showToast("Nama folder tidak boleh kosong")
            return
        }
        val currentFolders = (foldersState.value as? UiState.Success)?.data.orEmpty()
        if (currentFolders.any { it.nama.equals(cleanName, ignoreCase = true) }) {
            showToast("Folder \"$cleanName\" sudah ada")
            return
        }
        val nextOrder = (currentFolders.maxOfOrNull { it.urutan } ?: -1L) + 1L
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.addFolder(cleanName, nextOrder)
            _isBusy.value = false
            result.onSuccess {
                onSuccessClear()
                showToast("Folder \"$cleanName\" ditambahkan")
            }.onFailure { err ->
                showToast(err.localizedMessage ?: "Gagal menambahkan folder")
            }
        }
    }

    fun renameFolder(folder: LibraryFolder, newName: String) {
        if (!isAdmin) return
        val cleanNew = newName.trim()
        if (cleanNew.isEmpty()) {
            showToast("Nama folder tidak boleh kosong")
            return
        }
        if (cleanNew == folder.nama) {
            showToast("Nama folder belum berubah")
            return
        }
        val currentFolders = (foldersState.value as? UiState.Success)?.data.orEmpty()
        if (currentFolders.any { it.id != folder.id && it.nama.equals(cleanNew, ignoreCase = true) }) {
            showToast("Nama folder \"$cleanNew\" sudah digunakan")
            return
        }
        val allBooks = (booksState.value as? UiState.Success)?.data.orEmpty()
        val booksInFolder = allBooks.filter { it.kategori.equals(folder.nama, ignoreCase = true) }

        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.renameFolder(folder, cleanNew, booksInFolder)
            _isBusy.value = false
            result.onSuccess {
                if (_openedFolder.value == folder.nama) {
                    _openedFolder.value = cleanNew
                }
                showToast("Folder diubah menjadi \"$cleanNew\"")
            }.onFailure { err ->
                showToast(err.localizedMessage ?: "Gagal mengubah nama folder")
            }
        }
    }

    fun addBook(judul: String, penulis: String, kategori: String, stokText: String, onSuccessClear: () -> Unit) {
        if (!isAdmin) return
        val cleanJudul = judul.trim()
        val cleanPenulis = penulis.trim()
        val cleanKategori = kategori.trim()
        val stok = stokText.trim().toLongOrNull()

        if (cleanJudul.isEmpty() || cleanPenulis.isEmpty() || cleanKategori.isEmpty()) {
            showToast("Judul, penulis, dan folder wajib diisi")
            return
        }
        if (stok == null || stok < 1L) {
            showToast("Jumlah stok minimal 1")
            return
        }

        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.addBook(cleanJudul, cleanPenulis, cleanKategori, stok)
            _isBusy.value = false
            result.onSuccess {
                onSuccessClear()
                showToast("Buku \"$cleanJudul\" ditambahkan")
            }.onFailure { err ->
                showToast(err.localizedMessage ?: "Gagal menambahkan buku")
            }
        }
    }

    fun resetSampleData() {
        if (!isAdmin) return
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.seedInitialData(resetExisting = true)
            _isBusy.value = false
            result.onSuccess {
                _openedFolder.value = null
                _pendingDeleteBookId.value = null
                showToast("Data contoh berhasil dikembalikan")
            }.onFailure { err ->
                showToast(err.localizedMessage ?: "Gagal mereset data contoh")
            }
        }
    }

    private companion object {
        const val TAG = "LibraryVM"
    }
}
