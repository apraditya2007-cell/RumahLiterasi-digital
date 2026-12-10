package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.LibraryBook
import com.example.data.LibraryFolder
import com.example.ui.theme.LocalLiterasiColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminTab(
    foldersState: UiState<List<LibraryFolder>>,
    booksState: UiState<List<LibraryBook>>,
    isBusy: Boolean,
    onAddFolder: (String, () -> Unit) -> Unit,
    onRenameFolder: (LibraryFolder, String) -> Unit,
    onAddBook: (String, String, String, String, () -> Unit) -> Unit,
    onResetSampleData: () -> Unit,
    modifier: Modifier = Modifier
) {
    val semantic = LocalLiterasiColors.current
    val folders = (foldersState as? UiState.Success)?.data.orEmpty()
    val books = (booksState as? UiState.Success)?.data.orEmpty()

    var newFolderName by remember { mutableStateOf("") }
    val folderEdits = remember { mutableStateMapOf<String, String>() }

    LaunchedEffect(folders) {
        folders.forEach { folder ->
            if (!folderEdits.containsKey(folder.id)) {
                folderEdits[folder.id] = folder.nama
            } else {
                // Keep synced when server updates folder name
                folderEdits[folder.id] = folder.nama
            }
        }
    }

    var bookTitle by remember { mutableStateOf("") }
    var bookAuthor by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("") }
    var bookStock by remember { mutableStateOf("1") }
    var dropdownExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(folders) {
        if (selectedCategory.isBlank() && folders.isNotEmpty()) {
            selectedCategory = folders.first().nama
        } else if (folders.isNotEmpty() && folders.none { it.nama == selectedCategory }) {
            selectedCategory = folders.first().nama
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Kelola Folder (Kategori)
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, semantic.border),
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Kelola folder (kategori)",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = newFolderName,
                        onValueChange = { newFolderName = it },
                        label = { Text("Nama folder baru") },
                        singleLine = true,
                        shape = MaterialTheme.shapes.small,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = semantic.border
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("new_folder_input")
                    )
                    Button(
                        onClick = {
                            onAddFolder(newFolderName) { newFolderName = "" }
                        },
                        enabled = !isBusy,
                        shape = CircleShape,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("add_folder_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CreateNewFolder,
                            contentDescription = "Tambah folder",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Tambah folder")
                    }
                }

                if (folders.isNotEmpty()) {
                    HorizontalDivider(color = semantic.border)
                }

                folders.forEach { folder ->
                    val count = books.count { it.kategori.equals(folder.nama, ignoreCase = true) }
                    val editedValue = folderEdits[folder.id] ?: folder.nama
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "📁 ${folder.nama} ($count judul)",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = semantic.mutedText
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = editedValue,
                                onValueChange = { folderEdits[folder.id] = it },
                                singleLine = true,
                                shape = MaterialTheme.shapes.small,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                                    unfocusedBorderColor = semantic.border
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("edit_folder_input_${folder.id}")
                            )
                            OutlinedButton(
                                onClick = { onRenameFolder(folder, editedValue) },
                                enabled = !isBusy,
                                shape = CircleShape,
                                border = BorderStroke(1.dp, semantic.border),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("save_folder_name_${folder.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Save,
                                    contentDescription = "Simpan nama folder",
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("Simpan nama")
                            }
                        }
                    }
                }
            }
        }

        // 2. Tambah Buku Baru
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, semantic.border),
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Tambah buku baru",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )

                OutlinedTextField(
                    value = bookTitle,
                    onValueChange = { bookTitle = it },
                    label = { Text("Judul") },
                    singleLine = true,
                    shape = MaterialTheme.shapes.small,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = semantic.border
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("new_book_title_input")
                )

                OutlinedTextField(
                    value = bookAuthor,
                    onValueChange = { bookAuthor = it },
                    label = { Text("Penulis") },
                    singleLine = true,
                    shape = MaterialTheme.shapes.small,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = semantic.border
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("new_book_author_input")
                )

                ExposedDropdownMenuBox(
                    expanded = dropdownExpanded,
                    onExpandedChange = { dropdownExpanded = !dropdownExpanded }
                ) {
                    OutlinedTextField(
                        value = selectedCategory,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Folder") },
                        trailingIcon = {
                            ExposedDropdownMenuDefaults.TrailingIcon(expanded = dropdownExpanded)
                        },
                        shape = MaterialTheme.shapes.small,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = semantic.border
                        ),
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth()
                            .testTag("new_book_folder_dropdown")
                    )

                    ExposedDropdownMenu(
                        expanded = dropdownExpanded,
                        onDismissRequest = { dropdownExpanded = false }
                    ) {
                        folders.forEach { folder ->
                            DropdownMenuItem(
                                text = { Text(folder.nama) },
                                onClick = {
                                    selectedCategory = folder.nama
                                    dropdownExpanded = false
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = bookStock,
                    onValueChange = { input ->
                        bookStock = input.filter { it.isDigit() }
                    },
                    label = { Text("Jumlah stok") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = MaterialTheme.shapes.small,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = semantic.border
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("new_book_stock_input")
                )

                Button(
                    onClick = {
                        onAddBook(bookTitle, bookAuthor, selectedCategory, bookStock) {
                            bookTitle = ""
                            bookAuthor = ""
                            bookStock = "1"
                        }
                    },
                    enabled = !isBusy,
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("add_book_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = "Tambah buku",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Tambah buku", style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        // 3. Reset Data Contoh
        OutlinedButton(
            onClick = onResetSampleData,
            enabled = !isBusy,
            shape = CircleShape,
            border = BorderStroke(1.dp, semantic.danger),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = semantic.danger),
            modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .testTag("reset_seed_data_button")
        ) {
            Icon(
                imageVector = Icons.Filled.RestartAlt,
                contentDescription = "Reset data contoh",
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text("Reset data contoh", style = MaterialTheme.typography.labelLarge)
        }
    }
}
