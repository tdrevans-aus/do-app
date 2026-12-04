package com.evansappstudio.doapp.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.evansappstudio.doapp.R
import com.evansappstudio.doapp.alarm.HealthFix
import com.evansappstudio.doapp.alarm.HealthItem
import com.evansappstudio.doapp.alarm.HealthReport
import com.evansappstudio.doapp.alarm.HealthStatus


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HealthCheckScreen(
    report: HealthReport,
    onBack: () -> Unit,
    onFix: (HealthFix) -> Unit,
    onTest: () -> Unit,
) {
    Scaffold(
        containerColor = DoLook.Ground,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.health_check)) },
                navigationIcon = {
                    TextButton(onClick = onBack) { Text(stringResource(R.string.back)) }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            item {
                Text(
                    text = stringResource(R.string.health_lead),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            items(report.items, key = { it.id }) { row ->
                HealthRow(row = row, onFix = onFix)
            }
            item {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp)) {
                    Button(onClick = onTest, modifier = Modifier.fillMaxWidth().heightIn(min = DoLook.MinTouch)) {
                        Text(stringResource(R.string.health_test_button))
                    }
                    if (report.testMessage.isNotEmpty()) {
                        Text(
                            text = report.testMessage,
                            modifier = Modifier.padding(top = 8.dp),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HealthRow(row: HealthItem, onFix: (HealthFix) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = statusLabel(row.status),
            color = statusColor(row.status),
            style = MaterialTheme.typography.labelLarge,
        )
        Text(text = row.title, style = MaterialTheme.typography.titleMedium)
        Text(text = row.explanation, style = MaterialTheme.typography.bodyMedium)
        if (row.fixes.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.fixes.forEach { fix ->
                    TextButton(onClick = { onFix(fix) }, modifier = Modifier.heightIn(min = DoLook.MinTouch)) { Text(fix.label) }
                }
            }
        }
    }
}

@Composable
private fun statusLabel(status: HealthStatus): String = when (status) {
    HealthStatus.OK -> stringResource(R.string.health_status_ok)
    HealthStatus.WARN -> stringResource(R.string.health_status_warning)
    HealthStatus.BLOCKED -> stringResource(R.string.health_status_blocked)
    HealthStatus.CHECK -> stringResource(R.string.health_status_check)
}

@Composable
private fun statusColor(status: HealthStatus): Color = when (status) {
    HealthStatus.OK -> MaterialTheme.colorScheme.primary
    HealthStatus.WARN -> DoLook.CatalogueInk
    HealthStatus.BLOCKED -> MaterialTheme.colorScheme.error
    HealthStatus.CHECK -> MaterialTheme.colorScheme.onSurfaceVariant
}
