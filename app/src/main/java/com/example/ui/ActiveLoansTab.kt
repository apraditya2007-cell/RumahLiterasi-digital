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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AssignmentReturn
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.LibraryLoan
import com.example.ui.theme.LocalLiterasiColors

@Composable
fun ActiveLoansTab(
    isSignedIn: Boolean,
    isAuthBusy: Boolean,
    loansState: UiState<List<LibraryLoan>>,
    isBusy: Boolean,
    onSignInClick: () -> Unit,
    onReturnClick: (LibraryLoan) -> Unit,
    modifier: Modifier = Modifier
) {
    val semantic = LocalLiterasiColors.current

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!isSignedIn) {
            AuthPromptCard(
                message = "Masuk dengan Google untuk melihat daftar peminjaman aktif dan mengembalikan buku.",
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
                        Text("Memuat peminjaman aktif…", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            is UiState.Error -> {
                ErrorStateCard(loansState.message)
            }

            is UiState.Success -> {
                val activeLoans = loansState.data.filter { it.kembali == null }
                if (activeLoans.isEmpty()) {
                    EmptyStateCard(stringResource(id = R.string.no_active_loans))
                } else {
                    val nowMillis = System.currentTimeMillis()
                    activeLoans.forEach { loan ->
                        val pinjamMillis = loan.pinjam?.toDate()?.time ?: nowMillis
                        val dueMillis = loan.jatuhTempo?.toDate()?.time ?: nowMillis
                        val overdueDays = calculateOverdueDays(dueMillis, nowMillis)
                        val isOverdue = overdueDays > 0L

                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, if (isOverdue) semantic.danger else semantic.border),
                            tonalElevation = 1.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = loan.bookTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Peminjam: ${loan.anggota}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Pinjam: ${formatIndonesianDate(pinjamMillis)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = semantic.mutedText
                                    )
                                    Text(
                                        text = "Jatuh tempo: ${formatIndonesianDate(dueMillis)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = semantic.mutedText
                                    )
                                }

                                if (isOverdue) {
                                    Text(
                                        text = "Terlambat $overdueDays hari. Setelah dikembalikan, tidak dapat meminjam selama 1 bulan",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = semantic.danger
                                    )
                                } else {
                                    Text(
                                        text = "Masih dalam masa pinjam",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = semantic.success
                                    )
                                }

                                Button(
                                    onClick = { onReturnClick(loan) },
                                    enabled = !isBusy,
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .minimumInteractiveComponentSize()
                                        .testTag("return_loan_${loan.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.AssignmentReturn,
                                        contentDescription = "Kembalikan buku",
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text("Kembalikan", style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
