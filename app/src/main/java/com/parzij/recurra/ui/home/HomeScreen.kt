package com.parzij.recurra.ui.home

import androidx.compose.ui.res.dimensionResource
import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.parzij.recurra.R
import com.parzij.recurra.ui.components.ScreenFeedback
import com.parzij.recurra.ui.session.UiError
import com.parzij.recurra.ui.components.BottomBarDestination
import com.parzij.recurra.ui.components.MainScreenScaffold
import com.parzij.recurra.ui.components.MoneyText
import com.parzij.recurra.ui.components.PaymentSummaryCard
import com.parzij.recurra.ui.components.SubscriptionAvatar
import com.parzij.recurra.ui.components.SubscriptionColor
import com.parzij.recurra.ui.theme.RecurraBackground
import com.parzij.recurra.ui.theme.RecurraPlum
import com.parzij.recurra.ui.theme.RecurraRed
import com.parzij.recurra.ui.theme.RecurraSand
import com.parzij.recurra.ui.theme.RecurraSlate
import com.parzij.recurra.ui.theme.RecurraTeal
import com.parzij.recurra.ui.theme.RecurraTheme
import com.parzij.recurra.ui.theme.RecurraWelcomeMint
import com.parzij.recurra.ui.theme.RecurraWelcomeRose
import com.parzij.recurra.ui.theme.RecurraWelcomeWallet

@Composable
fun HomeScreen(
    modifier: Modifier = Modifier,
    userName: String = "",
    onProfileClick: () -> Unit = {},
    onHomeClick: () -> Unit = {},
    onPaymentsClick: () -> Unit = {},
    onAddClick: () -> Unit = {},
    subscriptions: List<SubscriptionUi> = emptyList(),
    statistics: HomeStatisticsUi? = null,
    nextPayment: NextPaymentUi? = null,
    onSubscriptionLongClick: (String) -> Unit = {},
    onSubscriptionClick: (String) -> Unit = {},
    activeCount: Int? = null,
    loading: Boolean = false,
    error: UiError? = null,
    onRetry: () -> Unit = {},
    sortOrder: SubscriptionSortOrder = SubscriptionSortOrder.OLDEST_FIRST,
    onSortOrderChange: (SubscriptionSortOrder) -> Unit = {},
) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        val compact = maxHeight < 560.dp
        val compactSummary = maxWidth < 480.dp && maxHeight >= 720.dp && maxHeight >= maxWidth * 1.85f
        val screenMargin = dimensionResource(R.dimen.screen_margin)
        MainScreenScaffold(
            destination = BottomBarDestination.HOME,
            modifier = Modifier.fillMaxSize(),
            compactTopBar = compact,
            userName = userName,
            onProfileClick = onProfileClick,
            onHomeClick = onHomeClick,
            onPaymentsClick = onPaymentsClick,
            onAddClick = onAddClick,
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(top = if (compact) 6.dp else 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (loading || error != null) {
                    ScreenFeedback(loading, error, onRetry)
                }
                if (!loading && (statistics != null || error == null)) {
                    val zero = stringResource(R.string.home_zero_expenses)
                    MonthlyExpensesCard(
                        monthlyExpenses = statistics?.monthlyExpenses ?: zero,
                        subscriptionCount = (activeCount ?: 0).toString(),
                        yearlyExpenses = statistics?.yearlyExpenses ?: zero,
                        compact = compactSummary,
                        modifier = Modifier.padding(horizontal = screenMargin),
                    )
                }
                if (subscriptions.isEmpty()) {
                    if (!loading && error == null) {
                        EmptySubscriptionsState(
                            Modifier.weight(1f, fill = false).padding(top = if (compact) 12.dp else 40.dp),
                        )
                    }
                } else {
                    if (nextPayment != null) {
                        PaymentSummaryCard(
                            title = stringResource(R.string.home_next_payment),
                            subtitle = nextPayment.description,
                            amount = nextPayment.price,
                            minimumHeight = if (compactSummary) 64.dp else 72.dp,
                            verticalPadding = if (compactSummary) 9.dp else 12.dp,
                            modifier = Modifier.padding(horizontal = screenMargin)
                                .padding(top = when {
                                    compact -> 8.dp
                                    compactSummary -> 10.dp
                                    else -> 13.dp
                                }),
                        )
                    }
                    SubscriptionListHeader(
                        sortOrder = sortOrder,
                        onSortOrderChange = onSortOrderChange,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = screenMargin)
                            .padding(top = if (compact) 2.dp else 7.dp, bottom = 3.dp),
                    )
                    key(sortOrder) {
                        LazyColumn(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            contentPadding = PaddingValues(start = screenMargin, end = screenMargin, bottom = 120.dp),
                        ) {
                            itemsIndexed(
                                subscriptions,
                                key = { _, subscription -> subscription.id },
                            ) { index, subscription ->
                                SubscriptionListItem(
                                    subscription = subscription,
                                    color = SubscriptionColor.at(index),
                                    onSubscriptionLongClick = onSubscriptionLongClick,
                                    onSubscriptionClick = onSubscriptionClick,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SubscriptionListHeader(
    sortOrder: SubscriptionSortOrder,
    onSortOrderChange: (SubscriptionSortOrder) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    val currentOrder = stringResource(sortOrder.labelResource())
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.home_my_subscriptions),
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.headlineSmall,
            fontSize = 24.sp,
            fontWeight = FontWeight.SemiBold,
            color = colorResource(R.color.black),
        )
        Box {
            IconButton(
                onClick = { expanded = true },
                modifier = Modifier.semantics { stateDescription = currentOrder },
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_subscription_sort),
                    contentDescription = stringResource(R.string.home_subscription_sort),
                    tint = RecurraPlum,
                )
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                containerColor = RecurraBackground,
            ) {
                SubscriptionSortOrder.entries.forEach { order ->
                    val isSelected = order == sortOrder
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = stringResource(order.labelResource()),
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                            )
                        },
                        onClick = {
                            expanded = false
                            onSortOrderChange(order)
                        },
                        modifier = Modifier.semantics { selected = isSelected },
                        trailingIcon = {
                            if (isSelected) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_tick_circle),
                                    contentDescription = null,
                                    tint = RecurraPlum,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        },
                    )
                }
            }
        }
    }
}

private fun SubscriptionSortOrder.labelResource(): Int = when (this) {
    SubscriptionSortOrder.OLDEST_FIRST -> R.string.home_subscription_sort_oldest
    SubscriptionSortOrder.NEWEST_FIRST -> R.string.home_subscription_sort_newest
    SubscriptionSortOrder.NEXT_PAYMENT -> R.string.home_subscription_sort_next_payment
}

@Composable
private fun MonthlyExpensesCard(
    monthlyExpenses: String,
    subscriptionCount: String,
    yearlyExpenses: String,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .border(BorderStroke(2.dp, RecurraSand), RoundedCornerShape(22.dp))
                .padding(horizontal = 15.dp, vertical = if (compact) 9.dp else 12.dp),
        verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 11.dp),
    ) {
        Row(
            modifier = Modifier.heightIn(min = 60.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier =
                    Modifier.size(60.dp)
                        .background(RecurraWelcomeWallet, RoundedCornerShape(15.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_empty_wallet),
                    contentDescription = null,
                    modifier = Modifier.size(42.dp),
                    tint = Color.Unspecified,
                )
            }
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.home_monthly_expenses),
                    style =
                        MaterialTheme.typography.bodyMedium.copy(
                            platformStyle = PlatformTextStyle(includeFontPadding = false)
                        ),
                    color = RecurraSlate,
                    fontSize = 14.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Medium,
                )
                MoneyText(
                    text = monthlyExpenses,
                    style =
                        MaterialTheme.typography.displaySmall.copy(
                            platformStyle = PlatformTextStyle(includeFontPadding = false)
                        ),
                    color = RecurraPlum,
                    maximumFontSize = 44,
                    lineHeight = 46,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            StatisticsItem(
                icon = R.drawable.ic_bookmark,
                iconColor = RecurraTeal,
                iconBackground = RecurraWelcomeMint,
                value = subscriptionCount,
                label = stringResource(R.string.home_subscriptions_count),
                compact = compact,
                modifier = Modifier.weight(1f),
            )
            StatisticsItem(
                icon = R.drawable.ic_presentation_chart,
                iconColor = RecurraRed,
                iconBackground = RecurraWelcomeRose,
                value = yearlyExpenses,
                label = stringResource(R.string.home_per_year),
                compact = compact,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun StatisticsItem(
    @DrawableRes icon: Int,
    iconColor: Color,
    iconBackground: Color,
    value: String,
    label: String,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier
                .heightIn(min = if (compact) 56.dp else 60.dp)
                .border(BorderStroke(2.dp, RecurraSand), RoundedCornerShape(16.dp))
                .padding(horizontal = 12.dp, vertical = if (compact) 6.dp else 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(34.dp).background(iconBackground, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(icon),
                contentDescription = null,
                modifier = Modifier.size(24.dp),
                tint = iconColor,
            )
        }
        Column(Modifier.weight(1f)) {
            MoneyText(
                text = value,
                style =
                    MaterialTheme.typography.titleLarge.copy(
                        platformStyle = PlatformTextStyle(includeFontPadding = false)
                    ),
                color = colorResource(R.color.black),
                maximumFontSize = 24,
                lineHeight = 26,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = label,
                style =
                    MaterialTheme.typography.bodyMedium.copy(
                        platformStyle = PlatformTextStyle(includeFontPadding = false)
                    ),
                color = RecurraSlate,
                fontSize = 15.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

@Composable
private fun EmptySubscriptionsState(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.widthIn(max = 280.dp).fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(
            painter = painterResource(R.drawable.img_home_subscriptions),
            contentDescription = null,
            modifier = Modifier.fillMaxWidth().weight(1f, fill = false).height(190.dp),
            contentScale = ContentScale.Fit,
        )
        Spacer(Modifier.height(20.dp))
        Text(
            text = stringResource(R.string.home_empty_title),
            style =
                MaterialTheme.typography.headlineSmall.copy(
                    platformStyle = PlatformTextStyle(includeFontPadding = false)
                ),
            color = colorResource(R.color.black),
            fontWeight = FontWeight.SemiBold,
            fontSize = 24.sp,
            lineHeight = 30.sp,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.home_empty_description),
            style =
                MaterialTheme.typography.bodyMedium.copy(
                    platformStyle = PlatformTextStyle(includeFontPadding = false)
                ),
            color = RecurraSlate,
            fontWeight = FontWeight.Medium,
            fontSize = 15.sp,
            lineHeight = 18.sp,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun SubscriptionListItem(
    subscription: SubscriptionUi,
    color: SubscriptionColor,
    modifier: Modifier = Modifier,
    onSubscriptionLongClick: (String) -> Unit = {},
    onSubscriptionClick: (String) -> Unit = {},
) {
    val paused = subscription.status == SubscriptionStatus.PAUSED
    val textColor = if (paused) RecurraSlate else colorResource(R.color.black)
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .combinedClickable(
                    onClick = { onSubscriptionClick(subscription.id) },
                    onLongClick = { onSubscriptionLongClick(subscription.id) },
                ),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SubscriptionAvatar(
            initial = subscription.initial,
            color = if (paused) RecurraSlate else color.color,
        )
        Text(
            subscription.name,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge,
            fontSize = 20.sp,
            lineHeight = 25.sp,
            fontWeight = FontWeight.SemiBold,
            color = textColor,
        )
        Column(Modifier.widthIn(max = 150.dp), horizontalAlignment = Alignment.End) {
            MoneyText(
                text = subscription.price,
                style = MaterialTheme.typography.titleLarge,
                color = textColor,
                maximumFontSize = 19,
                lineHeight = 24,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                subscription.billingPeriod.homeLabel,
                style = MaterialTheme.typography.bodyMedium,
                fontSize = 15.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Medium,
                color = RecurraSlate,
            )
        }
    }
}

@Preview(showSystemUi = true)
@Composable
fun HomeScreenEmptyPreview() {
    RecurraTheme { HomeScreen(userName = "Вячеслав", subscriptions = emptyList()) }
}

@Preview(showSystemUi = true)
@Composable
fun HomeScreenPopulatedPreview() {
    RecurraTheme {
        HomeScreen(
            userName = "Вячеслав",
            subscriptions = DemoHomeSubscriptions,
            statistics = DemoHomeStatistics,
            nextPayment = DemoNextPayment,
            activeCount = 4,
        )
    }
}

@Preview(showSystemUi = true)
@Composable
fun HomeScreenPausedPreview() {
    RecurraTheme {
        HomeScreen(
            userName = "Вячеслав",
            subscriptions = DemoPausedHomeSubscriptions,
            statistics = DemoPausedHomeStatistics,
            activeCount = 3,
            nextPayment = DemoPausedNextPayment,
        )
    }
}
