package dev.sushnt.splurge.ui

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import androidx.compose.ui.platform.LocalContext
import dev.sushnt.splurge.AppContainer
import dev.sushnt.splurge.data.SplurgeRepository
import dev.sushnt.splurge.data.Snapshot
import dev.sushnt.splurge.ui.screens.AccountsScreen
import dev.sushnt.splurge.ui.screens.BudgetScreen
import dev.sushnt.splurge.ui.screens.EditTransactionScreen
import dev.sushnt.splurge.ui.screens.ExpenseEditorScreen
import dev.sushnt.splurge.ui.screens.HomeScreen
import dev.sushnt.splurge.ui.screens.IntroScreen
import dev.sushnt.splurge.ui.screens.LogInScreen
import dev.sushnt.splurge.ui.screens.PhoneScreen
import dev.sushnt.splurge.ui.screens.BackupCheckScreen
import dev.sushnt.splurge.ui.screens.SignUpScreen
import dev.sushnt.splurge.ui.screens.VerifyScreen
import dev.sushnt.splurge.ui.screens.WelcomeScreen
import dev.sushnt.splurge.ui.screens.OnboardingScreen
import dev.sushnt.splurge.ui.screens.PersonLedgerScreen
import dev.sushnt.splurge.ui.screens.ReviewSmsScreen
import dev.sushnt.splurge.ui.screens.SplitDoneScreen
import dev.sushnt.splurge.ui.screens.TransactionScreen
import dev.sushnt.splurge.ui.theme.G
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

// ---------------------------------------------------------------- Routes

// Before sign-in
@Serializable data object WelcomeRoute
@Serializable data object IntroRoute
@Serializable data object SignUpRoute
@Serializable data object LogInRoute
@Serializable data class PhoneRoute(val forLogin: Boolean)
@Serializable data object VerifyRoute

// After sign-in
@Serializable data object BackupCheckRoute
@Serializable data object OnboardingRoute
@Serializable data object HomeRoute
@Serializable data class TxnRoute(val id: Long)
@Serializable data class PersonRoute(val id: Long)
@Serializable data object AddExpenseRoute
@Serializable data class SplitRoute(val txnId: Long)
@Serializable data class SplitDoneRoute(val txnId: Long)
@Serializable data class EditTxnRoute(val id: Long)
@Serializable data object BudgetRoute
@Serializable data object AccountsRoute
@Serializable data class ReviewRoute(val pendingId: Long)

/** Something a notification asked us to open. */
sealed interface OpenRequest {
    data class Transaction(val id: Long) : OpenRequest
    data class PendingSms(val id: Long) : OpenRequest
    /** From a widget: split this payment. */
    data class Split(val txnId: Long) : OpenRequest
    /** From a widget: add an expense. */
    data object AddExpense : OpenRequest
}

// ---------------------------------------------------------------- App-wide state

class MainViewModel(val container: AppContainer) : ViewModel() {
    val repo: SplurgeRepository = container.repo

    /** null while the database is loading, so screens never flash an empty state. */
    val snapshot: StateFlow<Snapshot?> = repo.snapshot
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    var openRequest by mutableStateOf<OpenRequest?>(null)

    /** A suggestion notification was tapped: the Home card turns that feature on once the app is open. */
    var pendingSuggestion by mutableStateOf<String?>(null)

    /** False while the app lock screen is up, so nothing pops up over it. */
    var unlocked by mutableStateOf(true)

    fun run(block: suspend SplurgeRepository.() -> Unit) {
        viewModelScope.launch { repo.block() }
    }
}

// ---------------------------------------------------------------- Transitions

private const val NAV_MS = 360
private val pushEnter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
    slideInHorizontally(tween(NAV_MS, easing = FastOutSlowInEasing)) { it } + fadeIn(tween(NAV_MS))
}
private val pushExit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
    slideOutHorizontally(tween(NAV_MS, easing = FastOutSlowInEasing)) { -it / 4 } + fadeOut(tween(NAV_MS), targetAlpha = 0.3f)
}
private val popEnter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
    slideInHorizontally(tween(NAV_MS, easing = FastOutSlowInEasing)) { -it / 4 } + fadeIn(tween(NAV_MS), initialAlpha = 0.3f)
}
private val popExit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
    slideOutHorizontally(tween(NAV_MS, easing = FastOutSlowInEasing)) { it } + fadeOut(tween(NAV_MS))
}

/** Forms slide up from the bottom like iOS modals and slide back down when closed. */
private val modalEnter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
    slideInVertically(tween(420, easing = FastOutSlowInEasing)) { it } + fadeIn(tween(200))
}
private val modalExit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
    slideOutVertically(tween(380, easing = FastOutSlowInEasing)) { it } + fadeOut(tween(300))
}
private val behindModalExit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
    scaleOut(tween(420), targetScale = 0.94f) + fadeOut(tween(420), targetAlpha = 0.5f)
}
private val behindModalEnter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
    scaleIn(tween(380), initialScale = 0.94f) + fadeIn(tween(380), initialAlpha = 0.5f)
}

/** Every screen of the app and how it animates in and out. */
@Composable
fun SplurgeNavHost(vm: MainViewModel, authVm: AuthViewModel) {
    val nav = rememberNavController()
    val auth = vm.container.auth
    val prefs = vm.container.prefs
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    val backup = vm.container.backup

    // Where the app opens: sign-in first, then the backup check, then SMS setup, then home.
    // (Phone verification was dropped: Firebase only sends real SMS codes on a paid plan.)
    val start: Any = remember {
        when {
            !auth.isSignedIn -> WelcomeRoute
            !backup.isOwner() -> BackupCheckRoute
            !prefs.onboarded -> OnboardingRoute
            else -> HomeRoute
        }
    }

    /** Past the backup check: clear everything behind and go into the app. */
    fun proceed() {
        if (prefs.onboarded) nav.navigate(HomeRoute) { popUpTo(nav.graph.id) { inclusive = true } }
        else nav.navigate(OnboardingRoute) { popUpTo(nav.graph.id) { inclusive = true } }
    }

    /** Just signed in: check this phone against the account's backup first (once per account). */
    fun enterApp() {
        if (backup.isOwner()) proceed()
        else nav.navigate(BackupCheckRoute) { popUpTo(nav.graph.id) { inclusive = true } }
    }

    fun afterSignIn() = enterApp()

    fun signOutToWelcome() {
        scope.launch {
            auth.signOut(context)
            nav.navigate(WelcomeRoute) { popUpTo(nav.graph.id) { inclusive = true } }
        }
    }

    val request = vm.openRequest
    LaunchedEffect(request) {
        if (request is OpenRequest.PendingSms) {
            nav.navigate(ReviewRoute(request.id))
            vm.openRequest = null
        }
        // Widget taps: only once signed in and set up, so a widget never skips sign-in.
        val inApp = auth.isSignedIn && backup.isOwner() && prefs.onboarded
        when (request) {
            is OpenRequest.Split -> { if (inApp) nav.navigate(SplitRoute(request.txnId)); vm.openRequest = null }
            OpenRequest.AddExpense -> { if (inApp) nav.navigate(AddExpenseRoute); vm.openRequest = null }
            else -> Unit
        }
    }

    NavHost(
        navController = nav,
        startDestination = start,
        modifier = Modifier.fillMaxSize().background(G.Ground),
        enterTransition = pushEnter,
        exitTransition = pushExit,
        popEnterTransition = popEnter,
        popExitTransition = popExit,
    ) {
        // ------------------------------------------------ Sign-in
        composable<WelcomeRoute>(enterTransition = { fadeIn(tween(500)) }) {
            WelcomeScreen(onGetStarted = { nav.navigate(IntroRoute) }, onLogIn = { nav.navigate(LogInRoute) })
        }
        composable<IntroRoute> {
            IntroScreen(onCreateAccount = { nav.navigate(SignUpRoute) }, onLogIn = { nav.navigate(LogInRoute) })
        }
        composable<SignUpRoute> {
            SignUpScreen(
                authVm,
                onBack = { nav.goBack() },
                onSignedInWithGoogle = ::afterSignIn,
                onCodeSent = { nav.navigate(VerifyRoute) },
                onVerified = ::enterApp,
                onLogIn = { nav.navigate(LogInRoute) { popUpTo<SignUpRoute> { inclusive = true } } },
            )
        }
        composable<LogInRoute> {
            LogInScreen(
                authVm,
                onBack = { nav.goBack() },
                onSignedIn = ::afterSignIn,
                onCreateAccount = { nav.navigate(SignUpRoute) { popUpTo<LogInRoute> { inclusive = true } } },
            )
        }
        composable<PhoneRoute> { entry ->
            PhoneScreen(
                authVm,
                forLogin = entry.toRoute<PhoneRoute>().forLogin,
                // Opened straight from launch (signed in, no number yet): back means start over.
                onBack = { if (nav.previousBackStackEntry != null) nav.popBackStack() else signOutToWelcome() },
                onCodeSent = { nav.navigate(VerifyRoute) },
                onVerified = ::enterApp,
                onUseAnotherAccount = ::signOutToWelcome,
            )
        }
        composable<VerifyRoute> {
            VerifyScreen(authVm, onBack = { nav.goBack() }, onVerified = ::enterApp)
        }

        // ------------------------------------------------ App
        composable<BackupCheckRoute>(enterTransition = { fadeIn(tween(400)) }) {
            BackupCheckScreen(vm, onDone = ::proceed)
        }
        composable<OnboardingRoute>(
            exitTransition = { fadeOut(tween(400)) + scaleOut(tween(400), targetScale = 1.04f) },
        ) {
            OnboardingScreen(vm) {
                nav.navigate(HomeRoute) { popUpTo<OnboardingRoute> { inclusive = true } }
            }
        }
        composable<HomeRoute>(
            enterTransition = { fadeIn(tween(500)) + scaleIn(tween(500), initialScale = 0.97f) },
            exitTransition = {
                val modal = targetState.destination.route?.let { r -> modalRoutes.any { r.contains(it) } } == true
                if (modal) behindModalExit(this) else pushExit(this)
            },
            popEnterTransition = {
                val modal = initialState.destination.route?.let { r -> modalRoutes.any { r.contains(it) } } == true
                if (modal) behindModalEnter(this) else popEnter(this)
            },
        ) {
            HomeScreen(vm, nav)
        }
        composable<TxnRoute> { TransactionScreen(vm, nav, it.toRoute<TxnRoute>().id) }
        composable<PersonRoute> { PersonLedgerScreen(vm, nav, it.toRoute<PersonRoute>().id) }
        composable<AddExpenseRoute>(enterTransition = modalEnter, popExitTransition = modalExit) {
            ExpenseEditorScreen(vm, nav, existingTxnId = null)
        }
        composable<SplitRoute>(enterTransition = modalEnter, popExitTransition = modalExit) {
            ExpenseEditorScreen(vm, nav, existingTxnId = it.toRoute<SplitRoute>().txnId)
        }
        composable<SplitDoneRoute>(
            enterTransition = { fadeIn(tween(300)) + scaleIn(tween(300), initialScale = 0.92f) },
            popExitTransition = { fadeOut(tween(250)) },
        ) { SplitDoneScreen(vm, nav, it.toRoute<SplitDoneRoute>().txnId) }
        composable<EditTxnRoute>(enterTransition = modalEnter, popExitTransition = modalExit) {
            EditTransactionScreen(vm, nav, it.toRoute<EditTxnRoute>().id)
        }
        composable<BudgetRoute> { BudgetScreen(vm, nav) }
        composable<AccountsRoute> { AccountsScreen(vm, nav) }
        composable<ReviewRoute> { ReviewSmsScreen(vm, nav, it.toRoute<ReviewRoute>().pendingId) }
    }
}

private val modalRoutes = listOf("AddExpenseRoute", "SplitRoute", "EditTxnRoute")

fun NavHostController.goBack() {
    if (previousBackStackEntry != null) popBackStack()
}
