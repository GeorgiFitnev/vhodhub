package bg.vhodhub.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import bg.vhodhub.shared.api.ContextDto
import bg.vhodhub.shared.app.AppViewModel
import bg.vhodhub.shared.app.ShellState
import bg.vhodhub.shared.feature.parcels.ParcelsIntent
import bg.vhodhub.shared.feature.parcels.ParcelsViewModel
import bg.vhodhub.shared.nav.Screen
import bg.vhodhub.shared.session.SessionState
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * Root composable. It contains NO role checks: it renders whatever SessionState/NavModel say.
 * Auth, onboarding and most screens are placeholders — the point is to show how shared state drives the UI.
 */
@Composable
fun App() {
    MaterialTheme {
        val vm = koinViewModel<AppViewModel>()
        val shell by vm.state.collectAsState()
        when (val s = shell.session) {
            SessionState.Loading -> Centered { CircularProgressIndicator() }
            SessionState.SignedOut -> Centered { Text("TODO: login / register screen -> SessionManager.signIn / register") }
            SessionState.Onboarding -> Centered { Text("TODO: enter invite code (redeemInvite) or create building (createBuilding)") }
            is SessionState.Failed -> Centered { Button(onClick = vm::retry) { Text("Retry") } }
            is SessionState.PickContext -> ContextList(s.contexts, onPick = vm::switchContext)
            // key(): a new membership => a brand-new subtree and brand-new ViewModels; no state can bleed between roles/buildings.
            is SessionState.Active -> key(s.context.membershipId) { RoleShell(s, shell, vm) }
        }
    }
}

@Composable
private fun RoleShell(session: SessionState.Active, shell: ShellState, vm: AppViewModel) {
    val ctx = session.context
    var menu by remember { mutableStateOf(false) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("${ctx.buildingName}${ctx.entrance?.let { " вх. $it" } ?: ""} · ${ctx.role}${ctx.apartmentNumber?.let { " ап. $it" } ?: ""}") },
                actions = {
                    if (session.all.size > 1) {
                        TextButton(onClick = { menu = true }) { Text("Switch") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            session.all.forEach { c ->
                                DropdownMenuItem(text = { Text("${c.buildingName} · ${c.role}") }, onClick = { menu = false; vm.switchContext(c.membershipId) })
                            }
                        }
                    }
                    TextButton(onClick = vm::signOut) { Text("Sign out") }
                },
            )
        },
        bottomBar = {
            NavigationBar {
                shell.tabs.forEach { tab ->
                    NavigationBarItem(selected = tab.id == shell.selectedTab, onClick = { vm.selectTab(tab.id) }, icon = {}, label = { Text(tab.id.name) })
                }
            }
        },
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            shell.tabs.firstOrNull { it.id == shell.selectedTab }?.let { ScreenHost(it.root, ctx) }
        }
    }
}

@Composable
private fun ScreenHost(screen: Screen, ctx: ContextDto) {
    when (screen) {
        Screen.Parcels -> ParcelsScreen(ctx)
        else -> Centered { Text("TODO: ${screen.name}") }
    }
}

@Composable
private fun ParcelsScreen(ctx: ContextDto) {
    // Keyed by membershipId and parameterised with the context: a fresh ViewModel per active context.
    val vm = koinViewModel<ParcelsViewModel>(key = ctx.membershipId) { parametersOf(ctx) }
    val state by vm.state.collectAsState()
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        state.error?.let { Text("Error: $it", color = MaterialTheme.colorScheme.error) }
        state.parcels.forEach { p ->
            ListItem(
                headlineContent = { Text(p.carrier ?: "Parcel") },
                supportingContent = { Text("${p.status} · apt ${p.apartmentId.take(8)}") },
                trailingContent = {
                    if (vm.canLog) TextButton(onClick = { vm.onIntent(ParcelsIntent.Collect(p.id, "Resident")) }) { Text("Handed over") }
                },
            )
        }
        if (state.parcels.isEmpty() && !state.loading) Text("No parcels")
    }
}

@Composable
private fun ContextList(contexts: List<ContextDto>, onPick: (String) -> Unit) {
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("Choose where you are acting", style = MaterialTheme.typography.titleLarge)
        contexts.forEach { c ->
            ListItem(
                modifier = Modifier.clickable { onPick(c.membershipId) },
                headlineContent = { Text("${c.buildingName}${c.entrance?.let { " вх. $it" } ?: ""}") },
                supportingContent = { Text("${c.role}${c.apartmentNumber?.let { " · ап. $it" } ?: ""}") },
            )
        }
    }
}

@Composable
private fun Centered(content: @Composable () -> Unit) = Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() }
