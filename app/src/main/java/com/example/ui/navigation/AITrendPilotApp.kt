package com.example.ui.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.data.ai.GeminiAiService
import com.example.data.remote.RemoteBackendManager
import com.example.data.repository.TeamWorkspaceRepository
import com.example.data.repository.UserSecurityRepository
import com.example.data.security.performSignOut
import com.example.domain.model.AiTeamType
import com.example.domain.model.UiState
import com.example.ui.auth.AuthScreen
import com.example.ui.screens.AssistantScreen
import com.example.ui.screens.CommandHubScreen
import com.example.ui.screens.InstagramScreen
import com.example.ui.screens.SecuritySettingsScreen
import com.example.ui.screens.TeamsWorkspaceScreen
import com.example.ui.screens.VideoStudioScreen
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.OnePlusRed
import com.example.ui.viewmodel.AssistantViewModel
import com.example.ui.viewmodel.AutomationViewModel
import com.example.ui.viewmodel.CoreViewModel
import com.example.ui.viewmodel.FinanceViewModel
import com.example.ui.viewmodel.InstagramViewModel
import com.example.ui.viewmodel.ResearchViewModel
import com.example.ui.viewmodel.VideoTeamViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

enum class TopDestination(
    val route: String,
    val label: String,
    val icon: ImageVector
) {
    HUB("hub", "Hub", Icons.Filled.Dashboard),
    ASSISTANT("assistant", "Assistant", Icons.Filled.AutoAwesome),
    STUDIO("studio", "AI Studio", Icons.Filled.Movie),
    TEAMS("teams", "Teams", Icons.Filled.Groups),
    SECURITY("security", "Security", Icons.Filled.Security)
}

@Composable
fun AITrendPilotApp() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        key(user.uid) {
            AuthenticatedShell(
                currentUserId = user.uid,
                displayName = user.displayName ?: "AITrendPilot Creator",
                email = user.email.orEmpty()
            )
        }
    }
}

@Composable
private fun AuthenticatedShell(
    currentUserId: String,
    displayName: String,
    email: String
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val aiService = remember { GeminiAiService() }
    val remoteBackend = remember { RemoteBackendManager() }

    val coreViewModel: CoreViewModel = viewModel(
        key = "core_$currentUserId",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                CoreViewModel(
                    userRepo = UserSecurityRepository(db),
                    remoteBackend = remoteBackend,
                    currentUserId = currentUserId,
                    initialDisplayName = displayName,
                    initialEmail = email
                )
            }
        }
    )

    val assistantViewModel: AssistantViewModel = viewModel(
        key = "ast_$currentUserId",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                AssistantViewModel(
                    workspaceRepo = TeamWorkspaceRepository(db),
                    userRepo = UserSecurityRepository(db),
                    aiService = aiService,
                    currentUserId = currentUserId
                )
            }
        }
    )

    val videoViewModel: VideoTeamViewModel = viewModel(
        key = "vid_$currentUserId",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                VideoTeamViewModel(
                    workspaceRepo = TeamWorkspaceRepository(db),
                    userRepo = UserSecurityRepository(db),
                    aiService = aiService,
                    remoteBackend = remoteBackend,
                    currentUserId = currentUserId
                )
            }
        }
    )

    val instagramViewModel: InstagramViewModel = viewModel(
        key = "ig_$currentUserId",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                InstagramViewModel(
                    workspaceRepo = TeamWorkspaceRepository(db),
                    userRepo = UserSecurityRepository(db),
                    aiService = aiService,
                    remoteBackend = remoteBackend,
                    currentUserId = currentUserId
                )
            }
        }
    )

    val researchViewModel: ResearchViewModel = viewModel(
        key = "res_$currentUserId",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                ResearchViewModel(
                    workspaceRepo = TeamWorkspaceRepository(db),
                    userRepo = UserSecurityRepository(db),
                    aiService = aiService,
                    currentUserId = currentUserId
                )
            }
        }
    )

    val financeViewModel: FinanceViewModel = viewModel(
        key = "fin_$currentUserId",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                FinanceViewModel(
                    workspaceRepo = TeamWorkspaceRepository(db),
                    userRepo = UserSecurityRepository(db),
                    aiService = aiService,
                    currentUserId = currentUserId
                )
            }
        }
    )

    val automationViewModel: AutomationViewModel = viewModel(
        key = "auto_$currentUserId",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                AutomationViewModel(
                    workspaceRepo = TeamWorkspaceRepository(db),
                    userRepo = UserSecurityRepository(db),
                    aiService = aiService,
                    currentUserId = currentUserId
                )
            }
        }
    )

    val profileState by coreViewModel.profileState.collectAsStateWithLifecycle()
    val backendHealth by coreViewModel.backendHealth.collectAsStateWithLifecycle()
    val auditLogsState by coreViewModel.auditLogsState.collectAsStateWithLifecycle()
    val backendUrl = (profileState as? UiState.Success)?.data?.backendUrl.orEmpty()

    var currentDest by remember { mutableStateOf(TopDestination.HUB) }
    var studioSubTab by remember { mutableStateOf(AiTeamType.VIDEO) }
    var teamsSubTab by remember { mutableStateOf(AiTeamType.RESEARCH) }

    BackHandler(enabled = currentDest != TopDestination.HUB) {
        currentDest = TopDestination.HUB
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = ObsidianBlack,
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (!useRail) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        TopDestination.entries.forEach { dest ->
                            NavigationBarItem(
                                selected = currentDest == dest,
                                onClick = { currentDest = dest },
                                icon = { Icon(dest.icon, contentDescription = dest.label) },
                                label = { Text(dest.label) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = OnePlusRed,
                                    selectedTextColor = OnePlusRed,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer
                                ),
                                modifier = Modifier.testTag("nav_${dest.route}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                        TopDestination.entries.forEach { dest ->
                            NavigationRailItem(
                                selected = currentDest == dest,
                                onClick = { currentDest = dest },
                                icon = { Icon(dest.icon, contentDescription = dest.label) },
                                label = { Text(dest.label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = OnePlusRed,
                                    selectedTextColor = OnePlusRed,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer
                                ),
                                modifier = Modifier.testTag("rail_${dest.route}")
                            )
                        }
                    }
                }

                androidx.compose.foundation.layout.Column(modifier = Modifier.fillMaxSize()) {
                    if (currentDest == TopDestination.STUDIO) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = studioSubTab == AiTeamType.VIDEO,
                                onClick = { studioSubTab = AiTeamType.VIDEO },
                                label = { Text("AI Video Studio") }
                            )
                            FilterChip(
                                selected = studioSubTab == AiTeamType.INSTAGRAM,
                                onClick = { studioSubTab = AiTeamType.INSTAGRAM },
                                label = { Text("Instagram Team") }
                            )
                        }
                    }

                    when (currentDest) {
                        TopDestination.HUB -> CommandHubScreen(
                            profileState = profileState,
                            backendHealth = backendHealth,
                            auditLogsState = auditLogsState,
                            onOpenTeam = { team ->
                                when (team) {
                                    AiTeamType.ASSISTANT -> currentDest = TopDestination.ASSISTANT
                                    AiTeamType.VIDEO -> {
                                        studioSubTab = AiTeamType.VIDEO
                                        currentDest = TopDestination.STUDIO
                                    }
                                    AiTeamType.INSTAGRAM -> {
                                        studioSubTab = AiTeamType.INSTAGRAM
                                        currentDest = TopDestination.STUDIO
                                    }
                                    AiTeamType.RESEARCH, AiTeamType.FINANCE, AiTeamType.AUTOMATION -> {
                                        teamsSubTab = team
                                        currentDest = TopDestination.TEAMS
                                    }
                                }
                            },
                            onOpenSecurity = { currentDest = TopDestination.SECURITY }
                        )
                        TopDestination.ASSISTANT -> AssistantScreen(assistantViewModel)
                        TopDestination.STUDIO -> {
                            if (studioSubTab == AiTeamType.INSTAGRAM) {
                                InstagramScreen(instagramViewModel, backendHealth, backendUrl)
                            } else {
                                VideoStudioScreen(videoViewModel, backendHealth, backendUrl)
                            }
                        }
                        TopDestination.TEAMS -> TeamsWorkspaceScreen(
                            selectedTab = teamsSubTab,
                            onSelectTab = { teamsSubTab = it },
                            researchViewModel = researchViewModel,
                            financeViewModel = financeViewModel,
                            automationViewModel = automationViewModel
                        )
                        TopDestination.SECURITY -> SecuritySettingsScreen(
                            coreViewModel = coreViewModel,
                            profileState = profileState,
                            backendHealth = backendHealth,
                            auditLogsState = auditLogsState,
                            onSignOut = {
                                performSignOut(credentialManager, scope)
                            }
                        )
                    }
                }
            }
        }
    }
}
