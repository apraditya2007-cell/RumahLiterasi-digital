package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.LibraryBook
import com.example.data.LibraryFolder
import com.example.ui.theme.LocalLiterasiColors

@Composable
fun CatalogTab(
    foldersState: UiState<List<LibraryFolder>>,
    booksState: UiState<List<LibraryBook>>,
    memberName: String,
    searchQuery: String,
    openedFolder: String?,
    pendingDeleteBookId: String?,
    isAdmin: Boolean,
    isBusy: Boolean,
    onMemberNameChange: (String) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onOpenFolder: (String) -> Unit,
    onCloseFolder: () -> Unit,
    onBorrowClick: (LibraryBook) -> Unit,
    onDeleteBookClick: (LibraryBook) -> Unit,
    modifier: Modifier = Modifier
) {
    val semantic = LocalLiterasiColors.current

    if (openedFolder != null && searchQuery.isBlank()) {
        BackHandler { onCloseFolder() }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Member Name + Search Inputs (kept outside conditional branches so focus is never lost!)
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, semantic.border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = memberName,
                    onValueChange = onMemberNameChange,
                    label = { Text(stringResource(id = R.string.member_name_label)) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Person,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    },
                    singleLine = true,
                    shape = MaterialTheme.shapes.small,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = semantic.border
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("member_name_input")
                )

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    placeholder = { Text(stringResource(id = R.string.search_books_placeholder)) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = null,
                            tint = semantic.mutedText
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchQueryChange("") }) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Hapus pencarian"
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = MaterialTheme.shapes.small,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = semantic.border
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("search_books_input")
                )
            }
        }

        when {
            foldersState is UiState.Loading || booksState is UiState.Loading -> {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, semantic.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(24.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(12.dp))
                        Text("Memuat katalog perpustakaan…", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            foldersState is UiState.Error -> {
                ErrorStateCard(foldersState.message)
            }

            booksState is UiState.Error -> {
                ErrorStateCard(booksState.message)
            }

            else -> {
                val folders = (foldersState as UiState.Success).data
                val books = (booksState as UiState.Success).data
                val cleanQuery = searchQuery.trim()

                if (cleanQuery.isNotEmpty()) {
                    val matched = books.filter {
                        it.judul.contains(cleanQuery, ignoreCase = true) ||
                            it.penulis.contains(cleanQuery, ignoreCase = true)
                    }
                    Text(
                        text = "Hasil pencarian (${matched.size} buku)",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    if (matched.isEmpty()) {
                        EmptyStateCard("Tidak ada buku yang cocok dengan \"$cleanQuery\".")
                    } else {
                        BookCardsGrid(
                            books = matched,
                            showDelete = false,
                            pendingDeleteBookId = null,
                            isBusy = isBusy,
                            onBorrowClick = onBorrowClick,
                            onDeleteBookClick = onDeleteBookClick
                        )
                    }
                } else if (openedFolder != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onCloseFolder,
                            shape = CircleShape,
                            border = BorderStroke(1.dp, semantic.border),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("back_to_folders_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Kembali ke semua folder",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Semua folder", style = MaterialTheme.typography.labelLarge)
                        }

                        Text(
                            text = "📁 $openedFolder",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    val folderBooks = books.filter { it.kategori.equals(openedFolder, ignoreCase = true) }
                    if (folderBooks.isEmpty()) {
                        EmptyStateCard("Belum ada buku di folder \"$openedFolder\".")
                    } else {
                        BookCardsGrid(
                            books = folderBooks,
                            showDelete = isAdmin,
                            pendingDeleteBookId = pendingDeleteBookId,
                            isBusy = isBusy,
                            onBorrowClick = onBorrowClick,
                            onDeleteBookClick = onDeleteBookClick
                        )
                    }
                } else {
                    if (folders.isEmpty()) {
                        EmptyStateCard("Katalog folder masih kosong. Admin dapat menambahkan folder atau memulihkan data contoh.")
                    } else {
                        FolderCardsGrid(
                            folders = folders,
                            books = books,
                            onOpenFolder = onOpenFolder
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FolderCardsGrid(
    folders: List<LibraryFolder>,
    books: List<LibraryBook>,
    onOpenFolder: (String) -> Unit
) {
    val semantic = LocalLiterasiColors.current
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val columns = if (maxWidth >= 560.dp) 2 else 1
        val rows = folders.chunked(columns)

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            rows.forEach { rowFolders ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    rowFolders.forEach { folder ->
                        val bookCount = books.count { it.kategori.equals(folder.nama, ignoreCase = true) }
                        Surface(
                            onClick = { onOpenFolder(folder.nama) },
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, semantic.border),
                            tonalElevation = 1.dp,
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("folder_card_${folder.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Surface(
                                    shape = MaterialTheme.shapes.small,
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Folder,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(10.dp).size(24.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "📁 ${folder.nama}",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = "$bookCount judul",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = semantic.mutedText
                                    )
                                }
                            }
                        }
                    }
                    if (rowFolders.size < columns) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun BookCardsGrid(
    books: List<LibraryBook>,
    showDelete: Boolean,
    pendingDeleteBookId: String?,
    isBusy: Boolean,
    onBorrowClick: (LibraryBook) -> Unit,
    onDeleteBookClick: (LibraryBook) -> Unit
) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val columns = if (maxWidth >= 600.dp) 2 else 1
        val rows = books.chunked(columns)

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            rows.forEach { rowBooks ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    rowBooks.forEach { book ->
                        BookCard(
                            book = book,
                            showDelete = showDelete,
                            isPendingDelete = pendingDeleteBookId == book.id,
                            isBusy = isBusy,
                            onBorrowClick = { onBorrowClick(book) },
                            onDeleteClick = { onDeleteBookClick(book) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (rowBooks.size < columns) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun BookCard(
    book: LibraryBook,
    showDelete: Boolean,
    isPendingDelete: Boolean,
    isBusy: Boolean,
    onBorrowClick: () -> Unit,
    onDeleteClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val semantic = LocalLiterasiColors.current
    val inStock = book.stok > 0L

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, semantic.border),
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.MenuBook,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 2.dp).size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = book.judul,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = book.penulis,
                        style = MaterialTheme.typography.bodyMedium,
                        color = semantic.mutedText
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        text = book.kategori,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                Text(
                    text = "Stok: ${book.stok}",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = if (inStock) semantic.success else semantic.danger
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onBorrowClick,
                    enabled = inStock && !isBusy,
                    shape = CircleShape,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("borrow_book_${book.id}")
                ) {
                    Text("Pinjam", style = MaterialTheme.typography.labelLarge)
                }

                if (showDelete) {
                    Button(
                        onClick = onDeleteClick,
                        enabled = !isBusy,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = semantic.danger,
                            contentColor = MaterialTheme.colorScheme.onError
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("delete_book_${book.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Delete,
                            contentDescription = if (isPendingDelete) "Yakin hapus?" else "Hapus buku",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (isPendingDelete) "Yakin hapus?" else "Hapus",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun EmptyStateCard(text: String, modifier: Modifier = Modifier) {
    val semantic = LocalLiterasiColors.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, semantic.border)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = semantic.mutedText,
            modifier = Modifier.padding(20.dp)
        )
    }
}

@Composable
fun ErrorStateCard(text: String, modifier: Modifier = Modifier) {
    val semantic = LocalLiterasiColors.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, semantic.danger)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = semantic.danger,
            modifier = Modifier.padding(20.dp)
        )
    }
}
