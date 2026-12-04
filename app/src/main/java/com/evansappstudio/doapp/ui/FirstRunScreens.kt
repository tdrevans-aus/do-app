package com.evansappstudio.doapp.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.evansappstudio.doapp.R

/** One thing Android must allow. [optional] rows never show the red dot. */
data class PermissionItem(
    val title: String,
    val body: String,
    val allowed: Boolean,
    val optional: Boolean,
    val onAllow: () -> Unit,
)

/**
 * Spec 14 first run step 1 (design screen 1): let Do get through. Red dot means needed and
 * missing. "Test in 1 min" arms the health check's test alarm. Continue works with gaps; the
 * health check picks them up later.
 */
@Composable
fun FirstRunPermissionsScreen(
    items: List<PermissionItem>,
    testMessage: String,
    onTest: () -> Unit,
    onContinue: () -> Unit,
) {
    Surface(color = DoLook.Ground, modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.sysd_step, 1), color = DoLook.Secondary, style = MaterialTheme.typography.labelMedium)
            Text(
                stringResource(R.string.first_permissions_title),
                style = MaterialTheme.typography.headlineSmall,
                color = DoLook.Ink,
                modifier = Modifier.semantics { heading() },
            )
            Text(stringResource(R.string.first_permissions_body), color = DoLook.Secondary)
            items.forEach { item ->
                val missing = !item.allowed && !item.optional
                val state = stringResource(
                    when {
                        item.allowed -> R.string.alert_allowed
                        item.optional -> R.string.first_optional
                        else -> R.string.first_needed
                    },
                )
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Box(modifier = Modifier.padding(end = 10.dp).size(10.dp)) {
                        if (missing) Surface(color = DoLook.Alarm, shape = CircleShape, modifier = Modifier.size(10.dp)) {}
                    }
                    Column(modifier = Modifier.weight(1f).semantics(mergeDescendants = true) { stateDescription = state }) {
                        Text(item.title, color = DoLook.Ink, style = MaterialTheme.typography.titleSmall)
                        Text(item.body, color = DoLook.Secondary, style = MaterialTheme.typography.bodySmall)
                        Text(state, color = if (missing) DoLook.Alarm else DoLook.Secondary, style = MaterialTheme.typography.labelMedium)
                    }
                    if (!item.allowed) {
                        TextButton(onClick = item.onAllow, modifier = Modifier.heightIn(min = DoLook.MinTouch)) {
                            Text(stringResource(R.string.first_allow))
                        }
                    }
                }
            }
            OutlinedButton(onClick = onTest, modifier = Modifier.fillMaxWidth().heightIn(min = DoLook.MinTouch)) {
                Text(stringResource(R.string.first_test))
            }
            if (testMessage.isNotEmpty()) Text(testMessage, color = DoLook.Secondary)
            Spacer(Modifier.padding(4.dp))
            Button(
                onClick = onContinue,
                modifier = Modifier.fillMaxWidth().heightIn(min = DoLook.MinTouch),
                colors = ButtonDefaults.buttonColors(containerColor = DoLook.Ink, contentColor = DoLook.Ground),
            ) { Text(stringResource(R.string.sysd_next)) }
        }
    }
}
