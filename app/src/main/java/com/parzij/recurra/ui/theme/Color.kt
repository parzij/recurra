package com.parzij.recurra.ui.theme

import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val RecurraNavy = Color(0xFF1C223A)
val RecurraBlue = Color(0xFF104A65)
val RecurraTeal = Color(0xFF2F7D69)
val RecurraPlum = Color(0xFF552B5B)
val RecurraSlate = Color(0xFF5D6170)
val RecurraRed = Color(0xFFC63D4F)
val RecurraSand = Color(0xFFE5D4B6)
val RecurraCream = Color(0xFFF1E7D4)
val RecurraOrange = Color(0xFFF4901E)
val RecurraBackground = Color(0xFFF8F4E9)

val RecurraWelcomeCard = Color(0xFFF5EEDF)
val RecurraWelcomeWallet = Color(0xFF714577)
val RecurraWelcomeMint = Color(0xFFD2DED3)
val RecurraWelcomeRose = Color(0xFFF1D1D0)


internal val RecurraDisabledButton = Color(0xFFD8D8DB)

@Composable
internal fun recurraPrimaryButtonColors() = ButtonDefaults.buttonColors(
    containerColor = RecurraPlum,
    contentColor = Color.White,
    disabledContainerColor = RecurraDisabledButton,
    disabledContentColor = RecurraSlate,
)
