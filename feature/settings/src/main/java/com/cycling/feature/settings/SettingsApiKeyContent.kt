@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.cycling.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.cycling.core.designsystem.apple.appleBottomBarClearance
import com.cycling.core.designsystem.apple.AppleActionButton
import com.cycling.core.designsystem.apple.AppleTextAction
import com.cycling.core.designsystem.apple.AppleTextField
import com.cycling.core.designsystem.apple.AppleDims
import com.cycling.core.designsystem.apple.AppleType
import com.cycling.core.designsystem.apple.AppleTheme
import com.cycling.core.designsystem.components.M3SymbolIcon
import com.cycling.core.designsystem.components.SymbolIconName
import com.cycling.core.designsystem.theme.SonSpacing
import com.cycling.core.designsystem.R

@Composable
internal fun ApiKeyConfigContent(
    apiKeyInput: String,
    hasExistingKey: Boolean,
    onApiKeyInputChange: (String) -> Unit,
    onSaveApiKey: () -> Unit,
    onClearApiKey: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showApiKey by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(SonSpacing.medium)
            .imePadding()
    ) {
        if (hasExistingKey) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(AppleDims.cornerS))
                    .background(AppleTheme.colors.fill)
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                M3SymbolIcon(
                    name = SymbolIconName.CheckCircle,
                    filled = true,
                    contentDescription = null,
                    tint = AppleTheme.colors.key,
                    size = 18.dp
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.settings_api_configured),
                    style = AppleType.footnote,
                    color = AppleTheme.colors.label
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
        }

        Text(
            text = stringResource(R.string.settings_api_key_title),
            style = AppleType.sectionTitle,
            color = AppleTheme.colors.label
        )

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = stringResource(R.string.settings_api_key_description),
            style = AppleType.footnote,
            color = AppleTheme.colors.secondaryLabel
        )

        Spacer(modifier = Modifier.height(SonSpacing.large))

        key(showApiKey) {
            AppleTextField(
                value = apiKeyInput,
                onValueChange = onApiKeyInputChange,
                placeholder = stringResource(R.string.settings_api_key_placeholder),
                visualTransformation = if (showApiKey) {
                    VisualTransformation.None
                } else {
                    PasswordVisualTransformation()
                }
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        AppleTextAction(
            label = if (showApiKey) {
                stringResource(R.string.settings_hide_api_key)
            } else {
                stringResource(R.string.settings_show_api_key)
            },
            onClick = { showApiKey = !showApiKey }
        )

        Spacer(modifier = Modifier.height(SonSpacing.large))

        AppleActionButton(
            label = stringResource(R.string.settings_save),
            onClick = onSaveApiKey,
            enabled = apiKeyInput.isNotBlank(),
            modifier = Modifier.fillMaxWidth()
        )

        if (hasExistingKey) {
            Spacer(modifier = Modifier.height(SonSpacing.medium))
            AppleActionButton(
                label = stringResource(R.string.settings_clear_api_key),
                onClick = onClearApiKey,
                filled = false,
                modifier = Modifier.fillMaxWidth()
            )
        }

        Spacer(modifier = Modifier.height(appleBottomBarClearance()))
    }
}

// ════════════════════════════════════════════════════════════════
// 音乐库统计
// ════════════════════════════════════════════════════════════════
