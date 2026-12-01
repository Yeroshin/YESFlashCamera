package com.yes.update.presentation.ui.views

import android.app.Activity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yes.shared.presentation.ui.theme.AppTheme
import com.yes.update.domain.model.UpdateType
import com.yes.update.presentation.contract.UpdateContract
import com.yes.update.presentation.model.UpdateUI

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpdateScreenSuccess(
    updateState: UpdateContract.UpdateState,
    onBackClick: () -> Unit,
    onCheckUpdate: (Activity) -> Unit,
    onStartUpdate: (Activity, UpdateUI) -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Обновление приложения", color = AppTheme.colors.textPrimary) },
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
                verticalArrangement = Arrangement.spacedBy(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                when (updateState) {
                    is UpdateContract.UpdateState.Idle -> {
                        Text(
                            text = "Проверьте наличие свежих обновлений для YES Flash Camera",
                            style = TextStyle(fontSize = 16.sp, color = AppTheme.colors.textSecondary),
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = { if (activity != null) onCheckUpdate(activity) },
                            modifier = Modifier.fillMaxWidth().height(50.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = AppTheme.colors.primaryAccent),
                            shape = RoundedCornerShape(25.dp)
                        ) {
                            Text("Проверить обновления", style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Bold, color = AppTheme.colors.background))
                        }
                    }
                    is UpdateContract.UpdateState.Checking -> {
                        CircularProgressIndicator(color = AppTheme.colors.primaryAccent)
                        Text(
                            text = "Проверка обновлений...",
                            style = TextStyle(fontSize = 16.sp, color = AppTheme.colors.textSecondary)
                        )
                    }
                    is UpdateContract.UpdateState.UpToDate -> {
                        Text(
                            text = "✅ У вас установлена последняя версия YES Flash Camera.",
                            style = TextStyle(fontSize = 16.sp, color = AppTheme.colors.textPrimary, fontWeight = FontWeight.Medium),
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = { if (activity != null) onCheckUpdate(activity) },
                            modifier = Modifier.fillMaxWidth().height(50.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = AppTheme.colors.surface),
                            shape = RoundedCornerShape(25.dp)
                        ) {
                            Text("Проверить снова", style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Bold, color = AppTheme.colors.textPrimary))
                        }
                    }
                    is UpdateContract.UpdateState.Available -> {
                        val update = updateState.update
                        val isImmediate = update.updateType == UpdateType.IMMEDIATE
                        val days = update.stalenessDays ?: 0

                        Text(
                            text = if (isImmediate) "⚠️ Принудительное обновление" else "✨ Доступно обновление",
                            style = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold, color = AppTheme.colors.primaryAccent),
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = if (isImmediate)
                                "Прошло более $days дней с момента релиза версии. Требуется обязательное обновление для продолжения работы."
                            else
                                "Доступно мягкое обновление (FLEXIBLE). Вы можете обновиться сейчас или продолжить работу.",
                            style = TextStyle(fontSize = 14.sp, color = AppTheme.colors.textSecondary),
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = { if (activity != null) onStartUpdate(activity, update) },
                            modifier = Modifier.fillMaxWidth().height(50.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = AppTheme.colors.primaryAccent),
                            shape = RoundedCornerShape(25.dp)
                        ) {
                            Text("Обновить сейчас", style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Bold, color = AppTheme.colors.background))
                        }
                    }
                    is UpdateContract.UpdateState.Error -> {
                        Text(
                            text = "⚠️ Ошибка: ${updateState.message}",
                            style = TextStyle(fontSize = 14.sp, color = AppTheme.colors.textSecondary),
                            textAlign = TextAlign.Center
                        )
                        Button(
                            onClick = { if (activity != null) onCheckUpdate(activity) },
                            modifier = Modifier.fillMaxWidth().height(50.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = AppTheme.colors.primaryAccent),
                            shape = RoundedCornerShape(25.dp)
                        ) {
                            Text("Повторить", style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Bold, color = AppTheme.colors.background))
                        }
                    }
                }
            }
        }
    }
}
