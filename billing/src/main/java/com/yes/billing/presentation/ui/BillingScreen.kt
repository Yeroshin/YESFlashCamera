package com.yes.billing.presentation.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yes.billing.presentation.contract.BillingContract
import com.yes.billing.presentation.ui.views.BillingScreenSuccess
import com.yes.billing.presentation.vm.BillingViewModel
import com.yes.shared.presentation.ui.theme.AppTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BillingScreen(
    billingViewModel: BillingViewModel,
    onBackClick: () -> Unit
) {
    LaunchedEffect(Unit) {
        billingViewModel.setEvent(
            BillingContract.Event.OnQueryProducts(
                listOf(
                    "yes_flash_sub_monthly",
                    "yes_flash_sub_yearly",
                    "yes_flash_lifetime"
                )
            )
        )
    }

    val viewState = billingViewModel.uiState.collectAsState()
    when (val state = viewState.value.billingState) {
        is BillingContract.BillingState.Success -> {
            BillingScreenSuccess(
                billingUI = state.billing,
                onBackClick = onBackClick,
                onSubscribe = { activity, productId ->
                    billingViewModel.setEvent(BillingContract.Event.OnSubscribe(activity, productId))
                },
                onRefresh = {
                    billingViewModel.setEvent(
                        BillingContract.Event.OnQueryProducts(
                            listOf(
                                "yes_flash_sub_monthly",
                                "yes_flash_sub_yearly",
                                "yes_flash_lifetime"
                            )
                        )
                    )
                }
            )
        }
        is BillingContract.BillingState.Loading -> {
            Scaffold(
                topBar = {
                    TopAppBar(
                        title = { Text("PRO Подписка", color = AppTheme.colors.textPrimary) },
                        navigationIcon = {
                            IconButton(onClick = onBackClick) {
                                Text("←", color = AppTheme.colors.textPrimary, style = MaterialTheme.typography.titleLarge)
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = AppTheme.colors.surface)
                    )
                },
                containerColor = AppTheme.colors.background
            ) { padding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        CircularProgressIndicator(color = AppTheme.colors.primaryAccent)
                        Text(
                            text = "Загрузка доступных тарифов...",
                            style = TextStyle(fontSize = 16.sp, color = AppTheme.colors.textSecondary)
                        )
                    }
                }
            }
        }
        is BillingContract.BillingState.Error -> {
            Scaffold(
                topBar = {
                    TopAppBar(
                        title = { Text("PRO Подписка", color = AppTheme.colors.textPrimary) },
                        navigationIcon = {
                            IconButton(onClick = onBackClick) {
                                Text("←", color = AppTheme.colors.textPrimary, style = MaterialTheme.typography.titleLarge)
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = AppTheme.colors.surface)
                    )
                },
                containerColor = AppTheme.colors.background
            ) { padding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Text(
                            text = "⚠️ Ошибка загрузки",
                            style = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold, color = AppTheme.colors.textPrimary)
                        )
                        Text(
                            text = state.message,
                            style = TextStyle(fontSize = 14.sp, color = AppTheme.colors.textSecondary),
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(
                            onClick = onBackClick,
                            colors = ButtonDefaults.buttonColors(containerColor = AppTheme.colors.primaryAccent)
                        ) {
                            Text("Назад", color = AppTheme.colors.background, style = TextStyle(fontWeight = FontWeight.Bold))
                        }
                    }
                }
            }
        }
    }
}
