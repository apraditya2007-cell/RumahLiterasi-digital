package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.LibraryBook
import com.example.data.LibraryLoan
import com.example.ui.theme.LocalLiterasiColors

@Composable
fun HistoryTab(
    isSignedIn: Boolean,
    isAuthBusy: Boolean,
    booksState: UiState<List<LibraryBook>>,
    loansState: UiState<List<LibraryLoan>>,
    onSignInClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val semantic = LocalLiterasiColors.current
    val books = (booksState as? UiState.Success)?.data.orEmpty()

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!isSignedIn) {
            AuthPromptCard(
                message = "Masuk dengan Google untuk melihat statistik dan riwayat transaksi perpustakaan.",
                isAuthBusy = isAuthBusy,
                onSignInClick = onSignInClick
            )
            return
        }

        when (loansState) {
            is UiState.Loading -> {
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
                        Text("Memuat riwayat transaksi…", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            is UiState.Error -> {
                ErrorStateCard(loansState.message)
            }

            is UiState.Success -> {
                val loans = loansState.data
                val activeCount = loans.count { it.kembali == null }

                // Three Stat Cards
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatCard(
                        label = "Judul Buku",
                        value = books.size.toString(),
                        modifier = Modifier.weight(1f)
                    )
                    StatCard(
                        label = "Sedang Dipinjam",
                        value = activeCount.toString(),
                        modifier = Modifier.weight(1f)
                    )
                    StatCard(
                        label = "Total Transaksi",
                        value = loans.size.toString(),
                        modifier = Modifier.weight(1f)
                    )
                }

                // Horizontally Scrollable Transaction Table
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, semantic.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (loans.isEmpty()) {
                        Text(
                            text = "Belum ada riwayat transaksi peminjaman.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = semantic.mutedText,
                            modifier = Modifier.padding(20.dp)
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                        ) {
                            Column {
                                // Header row
                                Row(
                                    modifier = Modifier
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    TableCell("Buku", 180.dp, bold = true)
                                    TableCell("Peminjam", 120.dp, bold = true)
                                    TableCell("Pinjam", 105.dp, bold = true)
                                    TableCell("Kembali", 105.dp, bold = true)
                                    TableCell("Status", 110.dp, bold = true)
                                }
                                HorizontalDivider(color = semantic.border)

                                loans.forEach { loan ->
                                    val pinjamMillis = loan.pinjam?.toDate()?.time ?: System.currentTimeMillis()
                                    val dueMillis = loan.jatuhTempo?.toDate()?.time ?: pinjamMillis
                                    val returnMillis = loan.kembali?.toDate()?.time

                                    val statusText: String
                                    val statusColor = when {
                                        returnMillis == null -> {
                                            statusText = "Aktif"
                                            MaterialTheme.colorScheme.primary
                                        }
                                        returnMillis > dueMillis -> {
                                            statusText = "Terlambat"
                                            semantic.danger
                                        }
                                        else -> {
                                            statusText = "Tepat waktu"
                                            semantic.success
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        TableCell(loan.bookTitle, 180.dp)
                                        TableCell(loan.anggota, 120.dp)
                                        TableCell(formatIndonesianDate(pinjamMillis), 105.dp)
                                        TableCell(
                                            text = if (returnMillis != null) formatIndonesianDate(returnMillis) else "Belum",
                                            width = 105.dp
                                        )
                                        Text(
                                            text = statusText,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Bold,
                                            color = statusColor,
                                            modifier = Modifier.width(110.dp)
                                        )
                                    }
                                    HorizontalDivider(color = semantic.border.copy(alpha = 0.6f))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val semantic = LocalLiterasiColors.current
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, semantic.border),
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = semantic.mutedText
            )
        }
    }
}

@Composable
private fun TableCell(
    text: String,
    width: Dp,
    bold: Boolean = false
) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .width(width)
            .padding(end = 8.dp)
    )
}
