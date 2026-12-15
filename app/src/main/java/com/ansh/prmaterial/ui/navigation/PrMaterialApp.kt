package com.ansh.prmaterial.ui.navigation

import android.app.DatePickerDialog
import android.content.Intent
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.ansh.prmaterial.domain.model.Group
import com.ansh.prmaterial.domain.model.InventoryItem
import com.ansh.prmaterial.domain.model.InventorySections
import com.ansh.prmaterial.domain.model.InventoryRequest
import com.ansh.prmaterial.domain.model.RequestStatus
import com.ansh.prmaterial.domain.model.UnitOfMeasure
import com.ansh.prmaterial.feature.auth.AuthViewModel
import com.ansh.prmaterial.feature.group.GroupViewModel
import com.ansh.prmaterial.feature.requests.RequestViewModel
import com.ansh.prmaterial.feature.inventory.InventoryViewModel
import com.ansh.prmaterial.feature.assets.AssetsScreen
import com.ansh.prmaterial.ui.theme.BrandOlive
import com.google.firebase.FirebaseApp
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.math.BigDecimal
import java.util.UUID

@Composable
fun PrMaterialApp(pushDestination: PushDestination? = null, onPushDestinationHandled: () -> Unit = {}) {
    val context = LocalContext.current
    if (FirebaseApp.getApps(context).isEmpty()) {
        SetupRequiredScreen()
        return
    }
    val authViewModel: AuthViewModel = hiltViewModel()
    val auth by authViewModel.state.collectAsState()
    val nav = rememberNavController()

    LaunchedEffect(pushDestination, auth.loading, auth.user?.uid) {
        val destination = pushDestination ?: return@LaunchedEffect
        if (auth.loading || auth.user == null) return@LaunchedEffect
        val route = when {
              destination.type.startsWith("inventory_") -> "inventory/${destination.groupId}"
            destination.requestId != null -> "detail/${destination.groupId}/${destination.requestId}"
            else -> "dashboard/${destination.groupId}"
        }
        nav.navigate(route) { popUpTo("gate"); launchSingleTop = true }
        onPushDestinationHandled()
    }

    NavHost(navController = nav, startDestination = "gate", modifier = Modifier.fillMaxSize().imePadding()) {
        composable("gate") {
            when {
                auth.loading -> LoadingScreen()
                auth.user == null -> AuthScreen(auth, authViewModel)
                else -> GroupChooserScreen(auth.user!!.uid, auth.user!!.name, onOpen = { group ->
                    nav.navigate("dashboard/${group.groupId}")
                }, onSignOut = authViewModel::signOut)
            }
        }
        composable("dashboard/{groupId}", arguments = listOf(navArgument("groupId") { type = NavType.StringType })) { entry ->
            val groupId = entry.arguments?.getString("groupId").orEmpty()
            val user = auth.user
            if (user == null) LoadingScreen() else DashboardScreen(
                groupId = groupId,
                userId = user.uid,
                onNewRequest = { nav.navigate("new/$groupId") },
                onOpenRequest = { requestId -> nav.navigate("detail/$groupId/$requestId") },
                onMembers = { nav.navigate("members/$groupId") },
                onInventory = { nav.navigate("inventory/$groupId") },
                onBack = { nav.popBackStack() }
            )
        }
        composable("new/{groupId}", arguments = listOf(navArgument("groupId") { type = NavType.StringType })) { entry ->
            val groupId = entry.arguments?.getString("groupId").orEmpty()
            val user = auth.user
            if (user == null) LoadingScreen() else NewRequestScreen(groupId, user.uid, onCreated = { id ->
                nav.navigate("edit/$groupId/$id") { popUpTo("new/$groupId") { inclusive = true } }
            }, onBack = { nav.popBackStack() })
        }
        composable("edit/{groupId}/{requestId}", arguments = listOf(
            navArgument("groupId") { type = NavType.StringType }, navArgument("requestId") { type = NavType.StringType }
        )) { entry ->
            val groupId = entry.arguments?.getString("groupId").orEmpty()
            val requestId = entry.arguments?.getString("requestId").orEmpty()
            val user = auth.user
            if (user == null) LoadingScreen() else RequestEditorScreen(groupId, requestId, user.uid,
                onReview = { nav.navigate("review/$groupId/$requestId") }, onBack = { nav.popBackStack() })
        }
        composable("review/{groupId}/{requestId}", arguments = listOf(
            navArgument("groupId") { type = NavType.StringType }, navArgument("requestId") { type = NavType.StringType }
        )) { entry ->
            val user = auth.user
            if (user == null) LoadingScreen() else RequestReviewScreen(
                entry.arguments?.getString("groupId").orEmpty(), entry.arguments?.getString("requestId").orEmpty(), user.uid,
                onEdit = { groupId, requestId -> nav.navigate("edit/$groupId/$requestId") },
                onSubmitted = { nav.popBackStack("dashboard/${entry.arguments?.getString("groupId")}", false) }
            )
        }
        composable("detail/{groupId}/{requestId}", arguments = listOf(
            navArgument("groupId") { type = NavType.StringType }, navArgument("requestId") { type = NavType.StringType }
        )) { entry ->
            val user = auth.user
            if (user == null) LoadingScreen() else RequestDetailScreen(
                entry.arguments?.getString("groupId").orEmpty(), entry.arguments?.getString("requestId").orEmpty(), user.uid,
                onEdit = { groupId, requestId -> nav.navigate("edit/$groupId/$requestId") },
                onBack = { nav.popBackStack() }
            )
        }
        composable("members/{groupId}", arguments = listOf(navArgument("groupId") { type = NavType.StringType })) { entry ->
            MembersScreen(entry.arguments?.getString("groupId").orEmpty(), onBack = { nav.popBackStack() })
        }
        composable("inventory/{groupId}", arguments = listOf(navArgument("groupId") { type = NavType.StringType })) { entry ->
            val user = auth.user
            if (user == null) LoadingScreen() else InventoryScreen(
                entry.arguments?.getString("groupId").orEmpty(), user.uid, onBack = { nav.popBackStack() }
            )
        }
    }
}

@Composable
private fun SetupRequiredScreen() {
    Scaffold { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(28.dp), verticalArrangement = Arrangement.Center) {
            BrandMark()
            Spacer(Modifier.height(24.dp))
            Text("Connect Firebase to continue", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(8.dp))
            Text("The app is ready for the Firebase project setup. Add the Android app configuration file and enable Email/Password sign-in, Firestore, and callable Functions.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(18.dp))
            Text("Project: prmaterial-procurement", style = MaterialTheme.typography.titleMedium)
            Text("Android application ID: com.ansh.prmaterial", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun LoadingScreen() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
}

@Composable
private fun AuthScreen(state: com.ansh.prmaterial.feature.auth.AuthUiState, viewModel: AuthViewModel) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    var register by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    Scaffold { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(horizontal = 24.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.Center
        ) {
            BrandMark()
            Spacer(Modifier.height(26.dp))
            Text(if (register) "Create your account" else "Welcome back", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(7.dp))
            Text(if (register) "Set up your profile to join your organisation." else "Sign in to manage inventory requests.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(22.dp))
            if (register) AppTextField(name, { name = it }, "Full name")
            AppTextField(email, { email = it }, "Email", keyboardType = KeyboardType.Email)
            AppTextField(password, { password = it }, "Password", keyboardType = KeyboardType.Password)
            state.error?.let { InlineError(it) }
            Spacer(Modifier.height(14.dp))
            Button(onClick = {
                if (register) viewModel.signUp(name, email, password) else viewModel.signIn(email, password)
            }, modifier = Modifier.fillMaxWidth().height(52.dp), enabled = !state.busy) {
                if (state.busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                else Text(if (register) "Create account" else "Sign in")
            }
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = {
                    coroutineScope.launch {
                        val resourceId = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
                        val serverClientId = resourceId.takeIf { it != 0 }?.let(context::getString).orEmpty()
                        if (serverClientId.isBlank()) {
                            viewModel.showError("Google sign-in is not fully configured. Refresh google-services.json after enabling Google sign-in in Firebase.")
                            return@launch
                        }
                        try {
                            val option = GetGoogleIdOption.Builder()
                                .setServerClientId(serverClientId)
                                .setFilterByAuthorizedAccounts(false)
                                .setAutoSelectEnabled(false)
                                .build()
                            val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
                            val result = credentialManager.getCredential(context, request)
                            val credential = result.credential
                            if (credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                                viewModel.signInWithGoogleIdToken(GoogleIdTokenCredential.createFrom(credential.data).idToken)
                            } else {
                                viewModel.showError("Google returned an unsupported sign-in credential. Please try again.")
                            }
                        } catch (_: GetCredentialCancellationException) {
                            // The user dismissed the account picker.
                        } catch (error: GetCredentialException) {
                            viewModel.showError(error.localizedMessage ?: "Google sign-in could not start. Please try again.")
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth().height(52.dp),
                enabled = !state.busy
            ) { Text("Continue with Google") }
            TextButton(onClick = { register = !register; viewModel.clearError() }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text(if (register) "Already have an account? Sign in" else "New to PrMaterial? Create an account")
            }
        }
    }
}

@Composable
private fun GroupChooserScreen(userId: String, userName: String, onOpen: (Group) -> Unit, onSignOut: () -> Unit) {
    val viewModel: GroupViewModel = hiltViewModel()
    val state by viewModel.state.collectAsState()
    var organisation by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }
    var joinCode by rememberSaveable { mutableStateOf("") }
    var groupToDelete by remember { mutableStateOf<Group?>(null) }
    var selectedTab by rememberSaveable { mutableStateOf(0) }
    LaunchedEffect(userId) { viewModel.observeGroups(userId) }
    val navigationLabels = listOf("Create", "Join", "Assets")

    Scaffold(bottomBar = {
        NavigationBar {
            navigationLabels.forEachIndexed { index, label ->
                NavigationBarItem(
                    selected = selectedTab == index,
                    onClick = { selectedTab = index },
                    icon = { HomeNavigationIcon(index, selectedTab == index) },
                    label = { Text(label) }
                )
            }
        }
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                BrandMark(34)
                Spacer(Modifier.width(10.dp))
                Text("PrMaterial", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                TextButton(onClick = onSignOut) { Text("Sign out") }
            }
            when (selectedTab) {
                0 -> LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    item {
                    Text("Create organisation", style = MaterialTheme.typography.headlineSmall)
                        Text("Set up a shared workspace for requests and assets.", Modifier.padding(top = 4.dp, bottom = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        AppTextField(organisation, { organisation = it }, "Organisation name")
                        AppTextField(description, { description = it }, "Description (optional)", singleLine = false)
                        Button(onClick = { viewModel.create(organisation, description) { onOpen(it) } }, enabled = !state.busy,
                            modifier = Modifier.fillMaxWidth().height(48.dp)) {
                            if (state.busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text("Create organisation")
                        }
                        state.error?.let { InlineError(it) }
                    }
                    item {
                        HorizontalDivider(Modifier.padding(vertical = 8.dp))
                        SectionLabel("Your organisations")
                        Text("Open a workspace to manage its requests.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (state.loading) item { CircularProgressIndicator(Modifier.padding(12.dp)) }
                    if (!state.loading && state.groups.isEmpty()) item {
                        Text("Your created and joined organisations will appear here.", Modifier.padding(vertical = 12.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    items(state.groups, key = { it.groupId }) { group ->
                        Card(
                            modifier = Modifier.fillMaxWidth().clickable { onOpen(group) },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(group.organisationName, style = MaterialTheme.typography.titleMedium)
                                    Text(if (group.ownerId == userId) "Owner" else "Member", Modifier.padding(top = 3.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (group.ownerId == userId) TextButton(onClick = { groupToDelete = group }, enabled = !state.busy) { Text("Delete") }
                            }
                        }
                    }
                    item { Spacer(Modifier.height(18.dp)) }
                }
                1 -> Column(Modifier.fillMaxSize().padding(horizontal = 20.dp), verticalArrangement = Arrangement.Top) {
                    Text("Join Organisation", style = MaterialTheme.typography.headlineSmall)
                    Text("Enter the unique join code shared by the group owner.", Modifier.padding(top = 4.dp, bottom = 14.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    AppTextField(joinCode, { joinCode = it.uppercase() }, "Unique join code")
                    OutlinedButton(onClick = { viewModel.join(joinCode) { onOpen(it) } }, enabled = !state.busy,
                        modifier = Modifier.fillMaxWidth().height(48.dp)) {
                        if (state.busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text("Join organisation")
                    }
                    state.error?.let { InlineError(it) }
                }
                else -> {
                    AssetsScreen(userId, userName)
                }
            }
        }
    }
    groupToDelete?.let { group ->
        AlertDialog(
            onDismissRequest = { if (!state.busy) groupToDelete = null },
            title = { Text("Delete ${group.organisationName}?") },
            text = { Text("The organisation will be deactivated, removed from this list, and become inaccessible to its members. Existing records are retained.") },
            confirmButton = {
                TextButton(enabled = !state.busy, onClick = {
                    viewModel.delete(group.groupId) { groupToDelete = null }
                }) { Text(if (state.busy) "Deleting..." else "Delete organisation") }
            },
            dismissButton = { TextButton(enabled = !state.busy, onClick = { groupToDelete = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun HomeNavigationIcon(destination: Int, selected: Boolean) {
    val color = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(Modifier.size(24.dp)) {
        val stroke = Stroke(width = 1.8.dp.toPx())
        when (destination) {
            0 -> {
                drawLine(color, Offset(size.width * .18f, size.height * .34f), Offset(size.width * .5f, size.height * .12f), strokeWidth = stroke.width)
                drawLine(color, Offset(size.width * .5f, size.height * .12f), Offset(size.width * .82f, size.height * .34f), strokeWidth = stroke.width)
                drawRect(color, Offset(size.width * .22f, size.height * .34f), androidx.compose.ui.geometry.Size(size.width * .56f, size.height * .5f), style = stroke)
                drawLine(color, Offset(size.width * .5f, size.height * .56f), Offset(size.width * .5f, size.height * .84f), strokeWidth = stroke.width)
            }
            1 -> {
                drawCircle(color, radius = size.width * .12f, center = Offset(size.width * .34f, size.height * .32f), style = stroke)
                drawCircle(color, radius = size.width * .1f, center = Offset(size.width * .68f, size.height * .36f), style = stroke)
                drawLine(color, Offset(size.width * .14f, size.height * .78f), Offset(size.width * .56f, size.height * .78f), strokeWidth = stroke.width)
                drawLine(color, Offset(size.width * .76f, size.height * .58f), Offset(size.width * .76f, size.height * .88f), strokeWidth = stroke.width)
                drawLine(color, Offset(size.width * .61f, size.height * .73f), Offset(size.width * .91f, size.height * .73f), strokeWidth = stroke.width)
            }
            else -> {
                drawRect(color, Offset(size.width * .16f, size.height * .18f), androidx.compose.ui.geometry.Size(size.width * .68f, size.height * .64f), style = stroke)
                drawLine(color, Offset(size.width * .27f, size.height * .38f), Offset(size.width * .73f, size.height * .38f), strokeWidth = stroke.width)
                drawLine(color, Offset(size.width * .27f, size.height * .57f), Offset(size.width * .73f, size.height * .57f), strokeWidth = stroke.width)
                drawCircle(color, radius = size.width * .045f, center = Offset(size.width * .36f, size.height * .38f))
                drawCircle(color, radius = size.width * .045f, center = Offset(size.width * .62f, size.height * .57f))
            }
        }
    }
}

@Composable
private fun DashboardScreen(
    groupId: String,
    userId: String,
    onNewRequest: () -> Unit,
    onOpenRequest: (String) -> Unit,
    onMembers: () -> Unit,
    onInventory: () -> Unit,
    onBack: () -> Unit
) {
    val requestViewModel: RequestViewModel = hiltViewModel()
    val groupViewModel: GroupViewModel = hiltViewModel()
    val requestsState by requestViewModel.state.collectAsState()
    val groupState by groupViewModel.state.collectAsState()
    val group = groupState.selectedGroup
    val isOwner = group?.ownerId == userId
    var selectedStatus by rememberSaveable { mutableStateOf("All statuses") }
    var homeFolder by rememberSaveable(groupId, isOwner) { mutableStateOf(if (isOwner) "Home" else "Requests") }
    var requestMemberFolder by rememberSaveable { mutableStateOf("") }
    var memberQuery by rememberSaveable { mutableStateOf("") }
    var dateFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var showFilters by rememberSaveable { mutableStateOf(false) }
    var pendingExport by remember { mutableStateOf<ByteArray?>(null) }
    var exportMessage by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val saveExcel = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    )) { uri ->
        val bytes = pendingExport
        if (uri != null && bytes != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                    ?: error("Could not open the selected file location.")
            }.onSuccess {
                exportMessage = "Excel report saved."
                val share = Intent(Intent.ACTION_SEND).apply {
                    type = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(share, "Share Excel report"))
            }.onFailure { exportMessage = it.message ?: "Could not save the Excel report." }
        }
        pendingExport = null
    }
    LaunchedEffect(groupId) { groupViewModel.observeGroup(groupId) }
    LaunchedEffect(groupId, group?.ownerId == userId) {
        groupViewModel.observeMembers(groupId, enabled = group?.ownerId == userId)
    }
    LaunchedEffect(groupId, userId, group?.ownerId) {
        if (group != null) requestViewModel.observe(groupId, userId, group.ownerId == userId)
    }
    val all = requestsState.requests
    val requests = all.filter { request ->
        val statusMatches = selectedStatus == "All statuses" || request.status.name == selectedStatus
        val dateMatches = dateFilter == null || request.createdAt.atZone(ZoneId.systemDefault()).toLocalDate().toString() == dateFilter
        statusMatches && dateMatches
    }
    val prioritizedRequests = requests.sortedWith(
        compareBy<InventoryRequest> {
            if (isOwner) when (it.status) {
                RequestStatus.SUBMITTED -> 0
                RequestStatus.UNDER_REVIEW -> 1
                RequestStatus.PR_RAISED -> 2
                RequestStatus.APPROVED -> 3
                RequestStatus.REJECTED -> 4
                RequestStatus.DRAFT -> 5
                RequestStatus.COMPLETED -> 6
            } else when (it.status) {
                RequestStatus.DRAFT -> 0
                RequestStatus.SUBMITTED -> 1
                RequestStatus.UNDER_REVIEW -> 2
                RequestStatus.APPROVED -> 3
                RequestStatus.PR_RAISED -> 4
                RequestStatus.REJECTED -> 5
                RequestStatus.COMPLETED -> 6
            }
        }.thenByDescending { it.updatedAt }
    )
    val drafts = prioritizedRequests.filter { it.status == RequestStatus.DRAFT }
    val memberHistory = prioritizedRequests.filter { it.status != RequestStatus.DRAFT }
    val pendingCount = all.count { it.status in setOf(RequestStatus.SUBMITTED, RequestStatus.UNDER_REVIEW, RequestStatus.PR_RAISED) }

    if (group == null) {
        LoadingScreen()
        return
    }

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), verticalArrangement = Arrangement.spacedBy(0.dp)) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shape = RoundedCornerShape(bottomStart = 16.dp, bottomEnd = 16.dp)
                ) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = onBack) { Text("Organisations", color = MaterialTheme.colorScheme.onPrimary) }
                            Spacer(Modifier.weight(1f))
                            if (isOwner) Spacer(Modifier.width(14.dp))
                            if (isOwner) TextButton(onClick = onMembers) { Text("Members · ${groupState.members.size}", color = MaterialTheme.colorScheme.onPrimary) }
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(group.organisationName, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onPrimary)
                        Text(if (isOwner) "Owner dashboard" else "Member dashboard", Modifier.padding(top = 4.dp), color = MaterialTheme.colorScheme.onPrimary.copy(alpha = .82f), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            item {
                FolderRow("Inventory", "PU Belts · Bearing · Spares", onInventory)
            }
            if (isOwner && homeFolder == "Home") item {
                FolderRow("Requests", "${all.size} ${if (all.size == 1) "request" else "requests"} · $pendingCount pending", {
                    homeFolder = "Requests"
                    requestMemberFolder = ""
                })
            }
            if (homeFolder == "Requests" && isOwner && requestMemberFolder.isEmpty()) {
                item {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp)) {
                        TextButton(onClick = { homeFolder = "Home" }) { Text("‹ Dashboard") }
                        Text("Requests", style = MaterialTheme.typography.headlineSmall)
                        Text("Choose a member to see their requests.", Modifier.padding(top = 3.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        AppTextField(memberQuery, { memberQuery = it }, "Search members")
                    }
                }
                val requestMembers = groupState.members.filter { it.userId != group.ownerId }
                val visibleMembers = requestMembers
                    .filter { memberQuery.isBlank() || it.name.contains(memberQuery, ignoreCase = true) }
                    .sortedBy { it.name.lowercase() }
                items(visibleMembers, key = { it.userId }) { member ->
                    val memberRequests = all.filter { it.createdBy == member.userId }
                    val pending = memberRequests.count { it.status in setOf(RequestStatus.SUBMITTED, RequestStatus.UNDER_REVIEW, RequestStatus.PR_RAISED) }
                    FolderRow(member.name, "${memberRequests.size} ${if (memberRequests.size == 1) "request" else "requests"} · $pending pending", { requestMemberFolder = member.userId })
                }
                if (visibleMembers.isEmpty()) item {
                    EmptyState(if (requestMembers.isEmpty()) "No members yet" else "No members found", if (requestMembers.isEmpty()) "Members who join this organisation will appear here." else "Try a different name.")
                }
            }
            if (homeFolder == "Requests" && isOwner && requestMemberFolder.isNotEmpty()) item {
                val member = groupState.members.firstOrNull { it.userId == requestMemberFolder }
                Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp)) {
                    TextButton(onClick = { requestMemberFolder = "" }) { Text("‹ Requests") }
                    Text(member?.name ?: "Member requests", style = MaterialTheme.typography.headlineSmall)
                    Text("Requests made by this member", Modifier.padding(top = 3.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { showFilters = !showFilters }, modifier = Modifier.weight(1f)) { Text(if (showFilters) "Hide filters" else "Filter requests") }
                        OutlinedButton(onClick = {
                            val name = group.organisationName
                            val date = LocalDate.now().toString()
                            requestViewModel.export(groupId, requestMemberFolder, name, date) { bytes ->
                                pendingExport = bytes
                                val safeName = name.replace(Regex("[^A-Za-z0-9_-]"), "_").take(40).ifBlank { "Inventory" }
                                saveExcel.launch("${safeName}_Requests_$date.xlsx")
                            }
                        }, enabled = !requestsState.busy, modifier = Modifier.weight(1f)) { Text("Export") }
                    }
                    if (showFilters) Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        StatusFilter(selectedStatus, onSelected = { selectedStatus = it })
                        DateFilter(dateFilter, onSelected = { dateFilter = it })
                    }
                    exportMessage?.let { Text(it, Modifier.padding(top = 6.dp), color = MaterialTheme.colorScheme.primary) }
                }
            }
            if (!isOwner) item {
                Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 18.dp)) {
                    Text("New request", style = MaterialTheme.typography.titleLarge)
                    Text("Create a request and add the items you need.", Modifier.padding(top = 3.dp, bottom = 12.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Button(onClick = onNewRequest, modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(12.dp)) {
                        Text("New request", style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
            if (homeFolder == "Requests" && isOwner && requestMemberFolder.isNotEmpty()) {
                val memberRequests = prioritizedRequests.filter { it.createdBy == requestMemberFolder }
                if (memberRequests.isEmpty()) item { EmptyState("No requests yet", "This member has no requests in this folder.") }
                else items(memberRequests, key = { it.requestId }) { request -> Box(Modifier.padding(horizontal = 18.dp, vertical = 5.dp)) { RequestCard(request, onClick = { onOpenRequest(request.requestId) }) } }
            } else if (homeFolder == "Requests" && requestsState.loading) item { LoadingScreen() }
            else if (homeFolder == "Requests" && !isOwner) {
                if (drafts.isNotEmpty()) item {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 4.dp)) {
                        Text("Continue draft", style = MaterialTheme.typography.titleLarge)
                        Text("Your saved requests", Modifier.padding(top = 2.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    }
                }
                items(drafts, key = { it.requestId }) { request ->
                    Box(Modifier.padding(horizontal = 18.dp, vertical = 5.dp)) {
                        MemberDraftCard(
                            request = request,
                            onOpen = { onOpenRequest(request.requestId) },
                            onDelete = { requestViewModel.removeDraft(groupId, request.requestId) }
                        )
                    }
                }
                item {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp)) {
                        Text("My requests", style = MaterialTheme.typography.titleLarge)
                    }
                }
                if (memberHistory.isEmpty() && drafts.isEmpty()) item {
                    EmptyState("No requests yet", "Create a request when you need inventory.")
                } else if (memberHistory.isEmpty()) item {
                    Text("Submitted requests will appear here.", Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else items(memberHistory, key = { it.requestId }) { request ->
                    Box(Modifier.padding(horizontal = 18.dp, vertical = 5.dp)) {
                        RequestCard(request, onClick = { onOpenRequest(request.requestId) })
                    }
                }
            }
            if (homeFolder == "Requests") requestsState.error?.let { message -> item { InlineError(message) } }
            if (homeFolder == "Home") item {
                val pending = all.count { it.status in setOf(RequestStatus.SUBMITTED, RequestStatus.UNDER_REVIEW, RequestStatus.PR_RAISED) }
                val approved = all.count { it.status == RequestStatus.APPROVED }
                val completed = all.count { it.status == RequestStatus.COMPLETED }
                val stats = if (isOwner) listOf(
                    "Members" to groupState.members.size.toString(), "Requests" to all.size.toString(),
                    "Pending" to pending.toString(), "Approved" to approved.toString(), "Completed" to completed.toString()
                ) else listOf(
                    "My requests" to all.size.toString(), "Pending" to pending.toString(),
                    "Approved" to approved.toString(), "Completed" to completed.toString()
                )
                Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp)) {
                    Text("Summary", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(10.dp))
                    stats.chunked(3).forEach { row ->
                        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { (label, value) -> StatCard(label, value, Modifier.weight(1f)) }
                            if (row.size < 3) repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                    if (isOwner && !group.joinCode.isNullOrBlank()) {
                        Spacer(Modifier.height(8.dp))
                        JoinCodeCard(group.joinCode.orEmpty())
                    }
                }
            }
            item { Spacer(Modifier.height(20.dp)) }
        }
    }
}

@Composable
private fun MemberDraftCard(request: InventoryRequest, onOpen: () -> Unit, onDelete: () -> Unit) {
    var confirmDelete by remember(request.requestId) { mutableStateOf(false) }
    Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.fillMaxWidth().padding(14.dp)) {
            Column(Modifier.fillMaxWidth().clickable(onClick = onOpen)) {
                Text(request.title?.takeIf(String::isNotBlank) ?: "Inventory request", style = MaterialTheme.typography.titleMedium)
                Text(request.itemCount?.let { "$it items · Draft" } ?: "Draft · Open to view items",
                    Modifier.padding(top = 3.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { confirmDelete = true }) { Text("Delete draft", color = MaterialTheme.colorScheme.error) }
                Button(onClick = onOpen) { Text("Continue") }
            }
        }
    }
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Delete this draft?") },
        text = { Text("The draft and its items will be permanently deleted.") },
        confirmButton = { TextButton(onClick = { onDelete(); confirmDelete = false }) { Text("Delete draft") } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } }
    )
}

@Composable
private fun FolderRow(title: String, subtitle: String, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick), shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("▣", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleLarge)
            Column(Modifier.weight(1f).padding(start = 14.dp)) { Text(title, style = MaterialTheme.typography.titleMedium); Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall) }
            Text("›", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.headlineSmall)
        }
    }
}
@Composable
private fun NewRequestScreen(groupId: String, userId: String, onCreated: (String) -> Unit, onBack: () -> Unit) {
    val viewModel: RequestViewModel = hiltViewModel()
    val state by viewModel.state.collectAsState()
    LaunchedEffect(groupId, userId) {
        viewModel.create(groupId, null) { onCreated(it.requestId) }
    }
    Scaffold { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            if (state.busy || state.loading) CircularProgressIndicator()
            Spacer(Modifier.height(16.dp))
            Text("Starting your draft", style = MaterialTheme.typography.titleLarge)
            state.error?.let { InlineError(it) }
            TextButton(onClick = onBack) { Text("Cancel") }
        }
    }
}

@Composable
private fun RequestEditorScreen(groupId: String, requestId: String, userId: String, onReview: () -> Unit, onBack: () -> Unit) {
    val viewModel: RequestViewModel = hiltViewModel()
    val state by viewModel.state.collectAsState()
    val request = state.requests.firstOrNull { it.requestId == requestId }
    val itemsState = remember { mutableStateListOf<InventoryItem>() }
    var loaded by rememberSaveable(requestId) { mutableStateOf(false) }
    var title by rememberSaveable(requestId) { mutableStateOf("") }
    var showItemForm by remember { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<InventoryItem?>(null) }
    LaunchedEffect(groupId, requestId) { viewModel.observeRequestDetails(groupId, requestId) }
    LaunchedEffect(request?.updatedAt) {
        if (request != null && !loaded) {
            title = request.title.orEmpty()
            itemsState.clear(); itemsState.addAll(request.items)
            loaded = true
        }
    }
    Scaffold { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp)) {
            TextButton(onClick = onBack, modifier = Modifier.padding(top = 6.dp)) { Text("Back") }
            Text("Request details", style = MaterialTheme.typography.headlineMedium)
            Text("Add and review the items you need.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(14.dp))
            AppTextField(title, { title = it }, "Request title (optional)")
            Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Items  ${itemsState.size}", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                OutlinedButton(onClick = { editingItem = null; showItemForm = true }) { Text("+ Add item") }
            }
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (itemsState.isEmpty()) item { EmptyState("No items added", "Add at least one item before submitting.") }
                items(itemsState, key = { it.itemId }) { item ->
                    InventoryItemCard(item, onEdit = { editingItem = item; showItemForm = true }, onDelete = { itemsState.remove(item) })
                }
            }
            state.error?.let { InlineError(it) }
            Button(onClick = {
                val updated = request?.copy(title = title, items = itemsState.mapIndexed { i, item -> item.copy(sequence = i + 1) })
                if (updated == null) viewModel.clearError()
                else viewModel.save(updated) { if (itemsState.isEmpty()) viewModel.clearError() else onReview() }
            }, enabled = !state.busy && request != null, modifier = Modifier.fillMaxWidth().height(52.dp).padding(bottom = 8.dp)) {
                Text(if (itemsState.isEmpty()) "Save draft" else "Review request")
            }
        }
    }
    if (showItemForm) ItemEditorDialog(editingItem, onDismiss = { showItemForm = false }, onSave = { item ->
        val oldIndex = editingItem?.let { old -> itemsState.indexOfFirst { it.itemId == old.itemId } } ?: -1
        if (oldIndex >= 0) itemsState[oldIndex] = item.copy(sequence = oldIndex + 1)
        else itemsState.add(item.copy(sequence = itemsState.size + 1))
        showItemForm = false
    })
}

@Composable
private fun RequestReviewScreen(groupId: String, requestId: String, userId: String, onEdit: (String, String) -> Unit, onSubmitted: () -> Unit) {
    val viewModel: RequestViewModel = hiltViewModel()
    val state by viewModel.state.collectAsState()
    val request = state.requests.firstOrNull { it.requestId == requestId }
    LaunchedEffect(groupId, requestId) { viewModel.observeRequestDetails(groupId, requestId) }
    Scaffold { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp)) {
            TextButton(onClick = { onEdit(groupId, requestId) }, modifier = Modifier.padding(top = 6.dp)) { Text("Edit request") }
            Text("Review request", style = MaterialTheme.typography.headlineMedium)
            Text("Check your items before sending them to the group owner.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(16.dp))
            if (state.loading || request == null) LoadingScreen() else {
                Text(request.title?.takeIf(String::isNotBlank) ?: "Inventory request", style = MaterialTheme.typography.titleLarge)
                Text("Requested by ${request.createdByName}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(12.dp))
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(request.items, key = { it.itemId }) { InventoryItemCard(it) }
                }
            }
            state.error?.let { InlineError(it) }
            Button(onClick = { viewModel.submit(groupId, requestId, onSubmitted) }, enabled = !state.busy && !request?.items.isNullOrEmpty(),
                modifier = Modifier.fillMaxWidth().height(52.dp).padding(bottom = 8.dp)) {
                Text(if (state.busy) "Submitting..." else "Submit request")
            }
        }
    }
}

@Composable
private fun RequestDetailScreen(groupId: String, requestId: String, userId: String, onEdit: (String, String) -> Unit, onBack: () -> Unit) {
    val requestViewModel: RequestViewModel = hiltViewModel()
    val groupViewModel: GroupViewModel = hiltViewModel()
    val state by requestViewModel.state.collectAsState()
    val groupState by groupViewModel.state.collectAsState()
    val request = state.requests.firstOrNull { it.requestId == requestId }
    val isOwner = groupState.selectedGroup?.ownerId == userId
    var showEditRequest by remember { mutableStateOf(false) }
    var showCompleteConfirmation by remember { mutableStateOf(false) }
    var note by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(groupId, requestId, userId, isOwner) {
        groupViewModel.observeGroup(groupId)
        requestViewModel.observeRequestDetails(groupId, requestId)
        requestViewModel.observeHistory(groupId, requestId)
    }
    Scaffold { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                TextButton(onClick = onBack, modifier = Modifier.padding(top = 6.dp)) { Text("Back") }
                Text("Request details", style = MaterialTheme.typography.headlineMedium)
            }
            if (request == null) item { LoadingScreen() } else {
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(Modifier.fillMaxWidth().padding(18.dp)) {
                            Text(request.title?.takeIf(String::isNotBlank) ?: "Inventory request", style = MaterialTheme.typography.titleLarge)
                            Text("By ${request.createdByName}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(10.dp))
                            StatusChip(request.status)
                            if (request.status == RequestStatus.PR_RAISED) {
                                Text("Items have been ordered. Mark completed after they are received.", Modifier.padding(top = 10.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (request.status == RequestStatus.COMPLETED) {
                                Text("Items from this request are in Inventory.", Modifier.padding(top = 10.dp), color = MaterialTheme.colorScheme.secondary)
                            }
                            request.modificationRequest?.note?.let { Text("Requested changes: $it", Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.secondary) }
                        }
                    }
                }
                if (!isOwner && request.createdBy == userId && request.status == RequestStatus.DRAFT) item {
                    Button(onClick = { onEdit(groupId, requestId) }, modifier = Modifier.fillMaxWidth()) { Text("Edit draft") }
                }
                item { Text("Items · ${request.items.size}", style = MaterialTheme.typography.titleLarge) }
                items(request.items, key = { it.itemId }) { InventoryItemCard(it) }
                if (isOwner) item {
                    OwnerActions(request.status,
                        onStatus = { status ->
                            if (status == RequestStatus.COMPLETED) showCompleteConfirmation = true
                            else requestViewModel.setStatus(groupId, requestId, status)
                        },
                        onRequestChanges = { showEditRequest = true })
                }
                item { Text("Status history", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 6.dp)) }
                if (state.history.isEmpty()) item { Text("Request created as ${request.status.label}", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                items(state.history, key = { it.transitionId }) { transition ->
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(Modifier.fillMaxWidth().padding(14.dp)) {
                            Text("${transition.fromStatus.label} to ${transition.toStatus.label}", fontWeight = FontWeight.SemiBold)
                            Text(transition.changedAt.atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("d MMM yyyy, h:mm a")), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            transition.note?.let { Text(it) }
                        }
                    }
                }
            }
            state.error?.let { item { InlineError(it) } }
            item { Spacer(Modifier.height(12.dp)) }
        }
    }
    if (showEditRequest) AlertDialog(
        onDismissRequest = { showEditRequest = false },
        title = { Text("Request modifications") },
        text = { Column { Text("The member can edit this request after you send a note."); AppTextField(note, { note = it }, "Changes needed", singleLine = false) } },
        confirmButton = { TextButton(onClick = { requestViewModel.requestEdits(groupId, requestId, note) { showEditRequest = false }; note = "" }, enabled = note.isNotBlank()) { Text("Reopen request") } },
        dismissButton = { TextButton(onClick = { showEditRequest = false }) { Text("Cancel") } }
    )
    if (showCompleteConfirmation) AlertDialog(
        onDismissRequest = { showCompleteConfirmation = false },
        title = { Text("Mark request completed?") },
        text = { Text("Confirm that the ordered items have been received. They will be added to Inventory for all group members.") },
        confirmButton = {
            TextButton(onClick = {
                showCompleteConfirmation = false
                requestViewModel.setStatus(groupId, requestId, RequestStatus.COMPLETED)
            }) { Text("Mark completed") }
        },
        dismissButton = { TextButton(onClick = { showCompleteConfirmation = false }) { Text("Cancel") } }
    )
}

@Composable
private fun OwnerActions(status: RequestStatus, onStatus: (RequestStatus) -> Unit, onRequestChanges: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Owner actions", style = MaterialTheme.typography.titleMedium)
            when (status) {
                RequestStatus.SUBMITTED -> {
                    Button(onClick = { onStatus(RequestStatus.UNDER_REVIEW) }, modifier = Modifier.fillMaxWidth()) { Text("Start review") }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { onStatus(RequestStatus.APPROVED) }, modifier = Modifier.weight(1f)) { Text("Approve") }
                        OutlinedButton(onClick = { onStatus(RequestStatus.REJECTED) }, modifier = Modifier.weight(1f)) { Text("Reject") }
                    }
                    OutlinedButton(onClick = onRequestChanges, modifier = Modifier.fillMaxWidth()) { Text("Request changes") }
                }
                RequestStatus.UNDER_REVIEW -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { onStatus(RequestStatus.APPROVED) }, modifier = Modifier.weight(1f)) { Text("Approve") }
                        OutlinedButton(onClick = { onStatus(RequestStatus.REJECTED) }, modifier = Modifier.weight(1f)) { Text("Reject") }
                    }
                    OutlinedButton(onClick = onRequestChanges, modifier = Modifier.fillMaxWidth()) { Text("Request changes") }
                }
                RequestStatus.APPROVED -> {
                    Button(onClick = { onStatus(RequestStatus.PR_RAISED) }, modifier = Modifier.fillMaxWidth()) { Text("Mark PR Raised") }
                    OutlinedButton(onClick = onRequestChanges, modifier = Modifier.fillMaxWidth()) { Text("Reopen for edits") }
                }
                RequestStatus.PR_RAISED -> {
                    Text("Ordered items can be completed after they are received.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Button(onClick = { onStatus(RequestStatus.COMPLETED) }, modifier = Modifier.fillMaxWidth()) { Text("Mark completed") }
                    OutlinedButton(onClick = onRequestChanges, modifier = Modifier.fillMaxWidth()) { Text("Reopen for edits") }
                }
                RequestStatus.REJECTED -> OutlinedButton(onClick = onRequestChanges, modifier = Modifier.fillMaxWidth()) { Text("Reopen for edits") }
                else -> Text("No status actions available.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun InventoryScreen(groupId: String, userId: String, onBack: () -> Unit) {
    val inventoryViewModel: InventoryViewModel = hiltViewModel()
    val groupViewModel: GroupViewModel = hiltViewModel()
    val state by inventoryViewModel.state.collectAsState()
    val groupState by groupViewModel.state.collectAsState()
    val group = groupState.selectedGroup
    var inventorySection by rememberSaveable { mutableStateOf(InventorySections.PU_BELTS) }
    var showCustomItemForm by remember { mutableStateOf(false) }
    LaunchedEffect(groupId) {
        groupViewModel.observeGroup(groupId)
        inventoryViewModel.observe(groupId)
    }

    val taken = state.items.sumOf { it.takenQuantity }.coerceAtLeast(0.0)
    val available = state.items.sumOf { (it.quantity - it.takenQuantity).coerceAtLeast(0.0) }
    Scaffold { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 18.dp)) {
            Row(Modifier.fillMaxWidth().padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onBack) { Text("‹  Dashboard") }
            }
            Text("Inventory", style = MaterialTheme.typography.headlineMedium)
            Text(group?.organisationName ?: "Organisation", Modifier.padding(top = 2.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Shared stock", Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleMedium)
            Text("Choose a section to view or add stock.", Modifier.padding(top = 2.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            val sectionItems = state.items.filter { item -> item.inventorySection.equals(inventorySection, ignoreCase = true) }
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                InventorySections.all.forEach { label ->
                    InventorySectionTab(label, sectionItems = state.items.count { it.inventorySection.equals(label, ignoreCase = true) }, selected = inventorySection == label, onClick = { inventorySection = label }, modifier = Modifier.weight(1f))
                }
            }
            if (group != null) {
                Button(onClick = { showCustomItemForm = true }, enabled = !state.addingCustomItem,
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp).height(48.dp), shape = RoundedCornerShape(12.dp)) {
                    Text(if (state.addingCustomItem) "Adding stock…" else "Add stock to $inventorySection")
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatCard("Items", sectionItems.size.toString(), Modifier.weight(1f))
                StatCard("Available", formatInventoryQuantity(sectionItems.sumOf { (it.quantity - it.takenQuantity).coerceAtLeast(0.0) }), Modifier.weight(1f))
                StatCard("Taken", formatInventoryQuantity(sectionItems.sumOf { it.takenQuantity }), Modifier.weight(1f))
            }
            state.error?.let { InlineError(it) }
            if (state.loading) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            } else if (sectionItems.isEmpty()) {
                EmptyState("No $inventorySection yet", "Matching items appear here when requests are completed.")
            } else {
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(sectionItems, key = { it.inventoryId }) { item ->
                        InventoryStockCard(
                            item = item,
                            busy = item.inventoryId in state.busyItemIds,
                            onAdjustmentConfirmed = { delta, onSuccess ->
                                inventoryViewModel.adjustTakenQuantity(groupId, item, delta, onSuccess)
                            }
                        )
                    }
                    item { Spacer(Modifier.height(12.dp)) }
                }
            }
        }
    }
    if (showCustomItemForm) ItemEditorDialog(
        initial = null,
        initialSection = inventorySection,
        onDismiss = { showCustomItemForm = false },
        onSave = { item ->
            inventoryViewModel.addCustomItem(groupId, item) { showCustomItemForm = false }
        }
    )
}

@Composable
private fun InventorySectionTab(label: String, sectionItems: Int, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Card(
        onClick = onClick,
        modifier = modifier.height(68.dp),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
            contentColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
        ),
        border = if (selected) null else androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(Modifier.fillMaxSize().padding(horizontal = 4.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1)
            Text("$sectionItems ${if (sectionItems == 1) "item" else "items"}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}

@Composable
private fun InventoryStockCard(
    item: com.ansh.prmaterial.domain.model.InventoryStockItem,
    busy: Boolean,
    onAdjustmentConfirmed: (Double, () -> Unit) -> Unit
) {
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    var returning by rememberSaveable(item.inventoryId) { mutableStateOf(false) }
    var pendingQuantity by rememberSaveable(item.inventoryId) { mutableStateOf("") }
    val quantity = formatInventoryQuantity(item.quantity)
    val taken = item.takenQuantity.coerceIn(0.0, item.quantity)
    val available = (item.quantity - taken).coerceAtLeast(0.0)
    val step = inventoryQuantityStep(item.quantity)
    val pending = pendingQuantity.toDoubleOrNull() ?: 0.0
    val adjustmentLimit = if (returning) taken else available
    val validPending = pending.isFinite() && pending > 0.0 && pending <= adjustmentLimit
    fun updatePending(value: Double) {
        pendingQuantity = if (value <= 0.000000001) "" else formatInventoryQuantity(value)
    }
    fun stepPending(direction: Double) {
        updatePending((pending + direction * step).coerceIn(0.0, adjustmentLimit))
    }
    val date = runCatching { LocalDate.parse(item.date).format(DateTimeFormatter.ofPattern("d MMM yyyy")) }.getOrDefault(item.date)
    Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(item.description, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Surface(
                    color = (if (available <= 0.000000001) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.secondary).copy(alpha = .12f),
                    contentColor = if (available <= 0.000000001) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.secondary,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(if (available <= 0.000000001) "Fully taken" else "In stock", Modifier.padding(horizontal = 9.dp, vertical = 5.dp), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                }
            }
            Text("$quantity ${item.uom.label}", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
            Text("Taken ${formatInventoryQuantity(taken)} · Available ${formatInventoryQuantity(available)}", Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (item.sourceRequestId == "custom") {
                Text("Custom item · Added by ${item.requesterName} · $date", Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Text("Request By ${item.requesterName} · Required $date", Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            item.sourceRequestTitle?.takeIf(String::isNotBlank)?.let {
                Text("Request: $it", Modifier.padding(top = 3.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (busy) {
                CircularProgressIndicator(Modifier.padding(top = 10.dp).size(20.dp), strokeWidth = 2.dp)
            } else {
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { returning = false; pendingQuantity = "" }, enabled = returning) { Text("Take out") }
                    TextButton(onClick = { returning = true; pendingQuantity = "" }, enabled = !returning && taken > 0.000000001) { Text("Return") }
                }
                Text(if (returning) "Quantity to return" else "Quantity to take out", style = MaterialTheme.typography.labelLarge)
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CounterRepeatButton(
                        label = "-",
                        description = "Decrease quantity",
                        enabled = pending > 0.000000001,
                        longPressTimeoutMillis = LocalViewConfiguration.current.longPressTimeoutMillis,
                        onStep = { stepPending(-1.0) }
                    )
                    OutlinedTextField(
                        value = pendingQuantity,
                        onValueChange = { candidate ->
                            if (candidate.matches(Regex("^\\d*(\\.\\d*)?$"))) pendingQuantity = candidate
                        },
                        modifier = Modifier.weight(1f),
                        label = { Text("Quantity") },
                        suffix = { Text(item.uom.label) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = {
                            focusManager.clearFocus()
                            keyboardController?.hide()
                        })
                    )
                    CounterRepeatButton(
                        label = "+",
                        description = "Increase quantity",
                        enabled = pending < adjustmentLimit - 0.000000001,
                        longPressTimeoutMillis = LocalViewConfiguration.current.longPressTimeoutMillis,
                        onStep = { stepPending(1.0) }
                    )
                }
                if (pending > adjustmentLimit && adjustmentLimit > 0.0) {
                    Text("Enter no more than ${formatInventoryQuantity(adjustmentLimit)} ${item.uom.label}.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                if (returning) {
                    OutlinedButton(
                        onClick = {
                            onAdjustmentConfirmed(-pending) { pendingQuantity = "" }
                        },
                        enabled = validPending && !busy,
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                    ) { Text("Confirm return") }
                } else {
                    Button(
                        onClick = {
                            onAdjustmentConfirmed(pending) { pendingQuantity = "" }
                        },
                        enabled = validPending && !busy,
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                    ) { Text("Confirm takeout") }
                }
            }
        }
    }
}

@Composable
private fun CounterRepeatButton(
    label: String,
    description: String,
    enabled: Boolean,
    longPressTimeoutMillis: Long,
    onStep: () -> Unit
) {
    val currentOnStep by rememberUpdatedState(onStep)
    val gestureScope = rememberCoroutineScope()
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (enabled) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant)
            .semantics {
                role = Role.Button
                contentDescription = description
                if (!enabled) disabled()
            }
            .pointerInput(enabled, longPressTimeoutMillis) {
                if (enabled) detectTapGestures(onPress = {
                    var repeated = false
                    val repeatJob = gestureScope.launch {
                        delay(longPressTimeoutMillis)
                        repeated = true
                        currentOnStep()
                        while (isActive) {
                            delay(110)
                            currentOnStep()
                        }
                    }
                    val released = try {
                        tryAwaitRelease()
                    } finally {
                        repeatJob.cancel()
                    }
                    if (released && !repeated) currentOnStep()
                })
            },
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = if (enabled) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.titleLarge)
    }
}

private fun inventoryQuantityStep(quantity: Double): Double {
    val scale = BigDecimal.valueOf(quantity).stripTrailingZeros().scale().coerceIn(0, 8)
    return BigDecimal.ONE.movePointLeft(scale).toDouble()
}

private fun formatInventoryQuantity(quantity: Double): String =
    BigDecimal.valueOf(quantity).setScale(8, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()

@Composable
private fun MembersScreen(groupId: String, onBack: () -> Unit) {
    val viewModel: GroupViewModel = hiltViewModel()
    val state by viewModel.state.collectAsState()
    LaunchedEffect(groupId) { viewModel.observeMembers(groupId) }
    Scaffold { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp)) {
            TextButton(onClick = onBack, modifier = Modifier.padding(top = 6.dp)) { Text("Dashboard") }
            Text("Group members", style = MaterialTheme.typography.headlineMedium)
            Text("${state.members.size} members", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(14.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(state.members, key = { it.userId }) { member ->
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(40.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape), contentAlignment = Alignment.Center) {
                                Text(member.name.take(1).uppercase(), color = MaterialTheme.colorScheme.onPrimaryContainer, fontWeight = FontWeight.Medium)
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(member.name, fontWeight = FontWeight.SemiBold)
                                Text(member.email, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(member.role.name.lowercase().replaceFirstChar(Char::uppercase), color = MaterialTheme.colorScheme.secondary)
                        }
                    }
                }
            }
            state.error?.let { InlineError(it) }
        }
    }
}

@Composable
private fun ItemEditorDialog(initial: InventoryItem?, initialSection: String? = null, onDismiss: () -> Unit, onSave: (InventoryItem) -> Unit) {
    var date by remember(initial?.itemId) { mutableStateOf(initial?.date ?: LocalDate.now().toString()) }
    var description by remember(initial?.itemId) { mutableStateOf(initial?.description.orEmpty()) }
    var model by remember(initial?.itemId) { mutableStateOf(initial?.model.orEmpty()) }
    var partNumber by remember(initial?.itemId) { mutableStateOf(initial?.partNumber.orEmpty()) }
    var quantity by remember(initial?.itemId) { mutableStateOf(initial?.quantity?.toString().orEmpty()) }
    var remark by remember(initial?.itemId) { mutableStateOf(initial?.remark.orEmpty()) }
    var uom by remember(initial?.itemId) { mutableStateOf(initial?.uom ?: UnitOfMeasure.NOS) }
    var inventorySection by remember(initial?.itemId, initialSection) { mutableStateOf(initial?.inventorySection ?: initialSection) }
    var error by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Add inventory item" else "Edit inventory item") },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    OutlinedButton(onClick = {
                        val current = runCatching { LocalDate.parse(date) }.getOrDefault(LocalDate.now())
                        DatePickerDialog(context, { _, year, month, day -> date = LocalDate.of(year, month + 1, day).toString() },
                            current.year, current.monthValue - 1, current.dayOfMonth).show()
                    }, modifier = Modifier.fillMaxWidth()) { Text("Requirement date · $date") }
                    AppTextField(description, { description = it; error = null }, "Item description *", singleLine = false)
                    AppTextField(model, { model = it }, "Model (optional)")
                    AppTextField(partNumber, { partNumber = it }, "Part number (optional)")
                    InventorySectionPicker(inventorySection, { inventorySection = it })
                    UnitPicker(uom, { uom = it })
                    AppTextField(quantity, { quantity = it; error = null }, "Quantity *", keyboardType = KeyboardType.Decimal)
                    AppTextField(remark, { remark = it }, "Remark (optional)", singleLine = false)
                    error?.let { InlineError(it) }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val amount = quantity.toDoubleOrNull()
                if (description.isBlank()) error = "Enter an item description."
                else if (inventorySection == null) error = "Choose PU Belts, Bearing, or Spares for this item."
                else if (amount == null || !amount.isFinite() || amount <= 0) error = "Enter a quantity greater than zero."
                else onSave(InventoryItem(initial?.itemId ?: UUID.randomUUID().toString(), initial?.sequence ?: 0, date,
                    description.trim(), model.trim().ifBlank { null }, partNumber.trim().ifBlank { null }, uom, amount, remark.trim().ifBlank { null }, inventorySection!!))
            }) { Text("Save item") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun InventorySectionPicker(selected: String?, onSelected: (String) -> Unit) {
    Column {
        Text("Inventory section *", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            InventorySections.all.forEach { section ->
                if (selected == section) Button(onClick = { onSelected(section) }, modifier = Modifier.weight(1f)) { Text(section) }
                else OutlinedButton(onClick = { onSelected(section) }, modifier = Modifier.weight(1f)) { Text(section) }
            }
        }
    }
}

@Composable
private fun UnitPicker(selected: UnitOfMeasure, onSelected: (UnitOfMeasure) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) { Text("Unit of measure · ${selected.label}") }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            UnitOfMeasure.entries.forEach { unit -> DropdownMenuItem(text = { Text(unit.label) }, onClick = { onSelected(unit); expanded = false }) }
        }
    }
}

@Composable
private fun StatusFilter(selected: String, onSelected: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { expanded = true }) { Text("Status · $selected") }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            (listOf("All statuses") + RequestStatus.entries.map { it.name }).forEach { option ->
                val label = RequestStatus.entries.firstOrNull { it.name == option }?.label ?: option
                DropdownMenuItem(text = { Text(label) }, onClick = { onSelected(option); expanded = false })
            }
        }
    }
}

@Composable
private fun DateFilter(selected: String?, onSelected: (String?) -> Unit) {
    val context = LocalContext.current
    OutlinedButton(onClick = {
        val initial = selected?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: LocalDate.now()
        DatePickerDialog(context, { _, year, month, day ->
            onSelected(LocalDate.of(year, month + 1, day).toString())
        }, initial.year, initial.monthValue - 1, initial.dayOfMonth).show()
    }) { Text(selected?.let { "Date · $it" } ?: "Any date") }
    if (selected != null) TextButton(onClick = { onSelected(null) }) { Text("Clear") }
}

@Composable
private fun JoinCodeCard(code: String) {
    val context = LocalContext.current
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Organisation join code", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(code, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onPrimaryContainer, fontWeight = FontWeight.SemiBold)
            }
            OutlinedButton(onClick = {
                val share = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, "Join our inventory group with code $code") }
                context.startActivity(Intent.createChooser(share, "Share join code"))
            }) { Text("Share") }
        }
    }
}

@Composable
private fun StatCard(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(modifier, shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(value, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}

@Composable
private fun RequestCard(request: InventoryRequest, onClick: () -> Unit, showContinue: Boolean = false) {
    Card(onClick = onClick, shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(request.title?.takeIf(String::isNotBlank) ?: "Inventory request", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                StatusChip(request.status)
            }
            val count = request.itemCount
            Text(if (count == null) request.createdByName else "${request.createdByName}  ·  $count item${if (count == 1) "" else "s"}",
                Modifier.padding(top = 6.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            Row(Modifier.fillMaxWidth().padding(top = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Updated ${request.updatedAt.atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("d MMM yyyy"))}",
                    Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (showContinue) Text("Continue draft", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
@Composable
private fun InventoryItemCard(item: InventoryItem, onEdit: (() -> Unit)? = null, onDelete: (() -> Unit)? = null) {
    val quantity = if (item.quantity % 1.0 == 0.0) item.quantity.toLong().toString() else item.quantity.toString()
    val requirementDate = runCatching { LocalDate.parse(item.date).format(DateTimeFormatter.ofPattern("d MMM yyyy")) }.getOrDefault(item.date)
    Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
            Text("${item.sequence}.  ${item.description}", style = MaterialTheme.typography.titleMedium)
            Row(Modifier.fillMaxWidth().padding(top = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("$quantity ${item.uom.label}", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text("Required $requirementDate", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            val details = listOfNotNull(item.model, item.partNumber).joinToString(" · ")
            if (details.isNotBlank()) Text(details, Modifier.padding(top = 5.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            item.remark?.let { Text(it, Modifier.padding(top = 4.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            if (onEdit != null || onDelete != null) Row(Modifier.align(Alignment.End)) {
                onEdit?.let { TextButton(onClick = it) { Text("Edit") } }
                onDelete?.let { TextButton(onClick = it) { Text("Remove") } }
            }
        }
    }
}
@Composable
private fun StatusChip(status: RequestStatus) {
    val color = when (status) {
        RequestStatus.APPROVED, RequestStatus.COMPLETED -> MaterialTheme.colorScheme.secondary
        RequestStatus.PR_RAISED -> MaterialTheme.colorScheme.tertiary
        RequestStatus.REJECTED -> MaterialTheme.colorScheme.error
        RequestStatus.UNDER_REVIEW -> MaterialTheme.colorScheme.tertiary
        RequestStatus.SUBMITTED -> MaterialTheme.colorScheme.primary
        RequestStatus.DRAFT -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(color = color.copy(alpha = .12f), contentColor = color, shape = RoundedCornerShape(8.dp)) {
        Text(status.label, Modifier.padding(horizontal = 9.dp, vertical = 5.dp), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
    }
}
@Composable
private fun EmptyState(title: String, message: String) {
    Column(Modifier.fillMaxWidth().padding(vertical = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(message, Modifier.padding(top = 5.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun InlineError(message: String) {
    Text(message, Modifier.fillMaxWidth().padding(top = 8.dp), color = MaterialTheme.colorScheme.error)
}

@Composable
private fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = modifier.padding(top = 12.dp, bottom = 8.dp))
}

@Composable
private fun AppTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    keyboardType: KeyboardType = KeyboardType.Text,
    singleLine: Boolean = true
) {
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = {
            focusManager.clearFocus()
            keyboardController?.hide()
        }),
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
        singleLine = singleLine,
        maxLines = if (singleLine) 1 else 3,
        shape = RoundedCornerShape(12.dp)
    )
}

@Composable
private fun BrandMark(size: Int = 48) {
    Box(Modifier.size(size.dp).background(BrandOlive, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
        Text("P", color = Color.White, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleLarge)
    }
}

