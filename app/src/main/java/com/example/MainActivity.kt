package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.attemptAutoSignIn
import com.example.auth.isVerifiedAdmin
import com.example.auth.onGoogleSignInClicked
import com.example.auth.signOut
import com.example.data.LibraryRepository
import com.example.ui.ActiveLoansTab
import com.example.ui.AdminTab
import com.example.ui.BottomToastOverlay
import com.example.ui.CatalogTab
import com.example.ui.HistoryTab
import com.example.ui.LibraryHeader
import com.example.ui.LibraryTab
import com.example.ui.LibraryViewModel
import com.example.ui.PillNavigationTabs
import com.example.ui.theme.LiterasiTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            LiterasiTheme {
                RumahLiterasiApp()
            }
        }
    }
}

@Composable
fun RumahLiterasiApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    var isAuthBusy by remember { mutableStateOf(false) }
    var authToast by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(Unit) {
        attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = { currentUser = Firebase.auth.currentUser },
            onUnauthenticated = {},
            scope = scope
        )
    }

    val user = currentUser
    val uid = user?.uid
    val isAdmin = user.isVerifiedAdmin()
    val sessionKey = "${uid ?: "guest"}_$isAdmin"

    key(sessionKey) {
        val viewModel: LibraryViewModel = viewModel(
            key = sessionKey,
            factory = viewModelFactory {
                initializer {
                    val app = checkNotNull(this[APPLICATION_KEY]) {
                        "APPLICATION_KEY missing from CreationExtras"
                    }
                    val databaseId = app.getString(R.string.firestore_database_id)
                    val db = FirebaseFirestore.getInstance(databaseId)
                    LibraryViewModel(
                        repository = LibraryRepository(db),
                        currentUserId = uid,
                        isAdmin = isAdmin
                    )
                }
            }
        )

        val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
        val memberName by viewModel.memberName.collectAsStateWithLifecycle()
        val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
        val openedFolder by viewModel.openedFolder.collectAsStateWithLifecycle()
        val pendingDeleteBookId by viewModel.pendingDeleteBookId.collectAsStateWithLifecycle()
        val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

        val foldersState by viewModel.foldersState.collectAsStateWithLifecycle()
        val booksState by viewModel.booksState.collectAsStateWithLifecycle()
        val loansState by viewModel.loansState.collectAsStateWithLifecycle()
        val blocksState by viewModel.blocksState.collectAsStateWithLifecycle()

        var activeToast by remember { mutableStateOf<String?>(null) }
        var toastVersion by remember { mutableStateOf(0) }

        LaunchedEffect(viewModel) {
            viewModel.toastMessages.collect { msg ->
                activeToast = msg
                toastVersion++
            }
        }

        LaunchedEffect(authToast) {
            val msg = authToast
            if (msg != null) {
                activeToast = msg
                toastVersion++
                authToast = null
            }
        }

        LaunchedEffect(toastVersion) {
            if (activeToast != null) {
                delay(2200)
                activeToast = null
            }
        }

        if (selectedTab != LibraryTab.KATALOG) {
            BackHandler {
                viewModel.selectTab(LibraryTab.KATALOG)
            }
        }

        val triggerGoogleSignIn: () -> Unit = {
            if (!isAuthBusy) {
                isAuthBusy = true
                onGoogleSignInClicked(
                    context = context,
                    credentialManager = credentialManager,
                    onAuthSuccess = {
                        isAuthBusy = false
                        currentUser = Firebase.auth.currentUser
                        authToast = "Berhasil masuk sebagai ${Firebase.auth.currentUser?.email ?: "Anggota"}"
                    },
                    onAuthError = { err ->
                        isAuthBusy = false
                        authToast = err
                    },
                    scope = scope,
                    onAuthCancelled = {
                        isAuthBusy = false
                    }
                )
            }
        }

        val triggerSignOut: () -> Unit = {
            signOut(
                credentialManager = credentialManager,
                scope = scope,
                onSignOutComplete = {
                    currentUser = null
                    authToast = "Anda telah keluar"
                }
            )
        }

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 760.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        LibraryHeader(
                            userEmail = user?.email,
                            isAdmin = isAdmin,
                            isAuthBusy = isAuthBusy,
                            onSignInClick = triggerGoogleSignIn,
                            onSignOutClick = triggerSignOut
                        )

                        PillNavigationTabs(
                            selectedTab = selectedTab,
                            isAdmin = isAdmin,
                            onSelectTab = viewModel::selectTab
                        )

                        when (selectedTab) {
                            LibraryTab.KATALOG -> CatalogTab(
                                foldersState = foldersState,
                                booksState = booksState,
                                memberName = memberName,
                                searchQuery = searchQuery,
                                openedFolder = openedFolder,
                                pendingDeleteBookId = pendingDeleteBookId,
                                isAdmin = isAdmin,
                                isBusy = isBusy,
                                onMemberNameChange = viewModel::updateMemberName,
                                onSearchQueryChange = viewModel::updateSearchQuery,
                                onOpenFolder = viewModel::openFolder,
                                onCloseFolder = viewModel::closeFolder,
                                onBorrowClick = viewModel::borrowBook,
                                onDeleteBookClick = viewModel::onDeleteBookClicked
                            )

                            LibraryTab.PEMINJAMAN_AKTIF -> ActiveLoansTab(
                                isSignedIn = uid != null,
                                isAuthBusy = isAuthBusy,
                                loansState = loansState,
                                isBusy = isBusy,
                                onSignInClick = triggerGoogleSignIn,
                                onReturnClick = viewModel::returnBook
                            )

                            LibraryTab.RIWAYAT -> HistoryTab(
                                isSignedIn = uid != null,
                                isAuthBusy = isAuthBusy,
                                booksState = booksState,
                                loansState = loansState,
                                onSignInClick = triggerGoogleSignIn
                            )

                            LibraryTab.ADMIN -> {
                                if (isAdmin) {
                                    AdminTab(
                                        foldersState = foldersState,
                                        booksState = booksState,
                                        isBusy = isBusy,
                                        onAddFolder = viewModel::addFolder,
                                        onRenameFolder = viewModel::renameFolder,
                                        onAddBook = viewModel::addBook,
                                        onResetSampleData = viewModel::resetSampleData
                                    )
                                }
                            }
                        }

                        // Extra bottom breathing room for toast overlay
                        Box(modifier = Modifier.padding(bottom = 56.dp))
                    }
                }

                BottomToastOverlay(
                    message = activeToast,
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }
        }
    }
}
