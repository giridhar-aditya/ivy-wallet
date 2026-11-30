package com.ivy.wallet.ui.theme.modal

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.ivy.design.l0_system.UI
import com.ivy.design.l0_system.style
import com.ivy.wallet.ui.theme.Red
import com.ivy.wallet.ui.theme.components.IvyTitleTextField
import java.util.UUID

/** Password prompt. The caller decides when to dismiss it, so it can stay open on an error. */
@Deprecated("Old design system. Use `:ivy-design` and Material3")
@Composable
fun BoxWithConstraintsScope.PasswordModal(
    visible: Boolean,
    title: String,
    description: String,
    hint: String,
    confirmLabel: String,
    allowEmpty: Boolean,
    dismiss: () -> Unit,
    errorMessage: String? = null,
    onConfirm: (String) -> Unit
) {
    val id = remember { UUID.randomUUID() }
    var password by remember(visible) { mutableStateOf(TextFieldValue("")) }

    IvyModal(
        id = id,
        visible = visible,
        dismiss = dismiss,
        PrimaryAction = {
            ModalSet(
                label = confirmLabel,
                enabled = allowEmpty || password.text.isNotEmpty()
            ) {
                onConfirm(password.text)
            }
        }
    ) {
        Spacer(Modifier.height(32.dp))

        Text(
            modifier = Modifier.padding(horizontal = 32.dp),
            text = title,
            style = UI.typo.b1.style(
                fontWeight = FontWeight.ExtraBold,
                color = UI.colors.pureInverse
            )
        )

        Spacer(Modifier.height(8.dp))

        Text(
            modifier = Modifier.padding(horizontal = 32.dp),
            text = description,
            style = UI.typo.b2.style(
                fontWeight = FontWeight.Medium,
                color = UI.colors.gray
            )
        )

        Spacer(Modifier.height(24.dp))

        IvyTitleTextField(
            modifier = Modifier.padding(horizontal = 32.dp),
            dividerModifier = Modifier.padding(horizontal = 24.dp),
            value = password,
            hint = hint,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(
                autoCorrect = false,
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Done,
                capitalization = KeyboardCapitalization.None
            )
        ) {
            password = it
        }

        if (errorMessage != null) {
            Spacer(Modifier.height(12.dp))

            Text(
                modifier = Modifier.padding(horizontal = 32.dp),
                text = errorMessage,
                style = UI.typo.b2.style(
                    fontWeight = FontWeight.Bold,
                    color = Red
                )
            )
        }

        Spacer(Modifier.height(48.dp))
    }
}
