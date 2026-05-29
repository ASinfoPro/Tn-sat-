package com.example

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.*
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.*
import com.example.data.database.BookmarkEntity
import com.example.data.database.ForumDatabase
import com.example.data.database.ForumRepository
import com.example.data.database.NotificationEntity
import com.example.ui.FeedState
import com.example.ui.MainActivityViewModel
import com.example.ui.MainActivityViewModelFactory
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.Screen
import com.example.ui.components.ForumWebView
import com.example.utils.NotificationHelper

class MainActivity : ComponentActivity() {
    private val TAG = "MainActivity"
    private lateinit var viewModel: MainActivityViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // 1. Initialize local notification channel
        NotificationHelper.createNotificationChannel(applicationContext)

        // 2. Initialize database and repository
        val database = ForumDatabase.getDatabase(applicationContext)
        val repository = ForumRepository(database)

        // 3. Initialize ViewModel using Factory
        val factory = MainActivityViewModelFactory(repository, applicationContext)
        viewModel = MainActivityViewModelFactory(repository, applicationContext).create(MainActivityViewModel::class.java)

        // 4. Check if we received an intent from a clicked notification
        handleNotificationIntent(intent)

        setContent {
            MyApplicationTheme {
                MainAppScreen(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        handleNotificationIntent(intent)
    }

    private fun handleNotificationIntent(intent: android.content.Intent?) {
        intent?.let {
            val hasClicked = it.getBooleanExtra("NOTIFICATION_CLICKED", false)
            val targetUrl = it.getStringExtra("TARGET_POST_URL")
            if (hasClicked && !targetUrl.isNullOrEmpty()) {
                Log.d(TAG, "Opened via alert notification click: $targetUrl")
                viewModel.navigateTo(Screen.WebViewBrowser(targetUrl))
            }
        }
    }
}

@Composable
fun MainAppScreen(viewModel: MainActivityViewModel) {
    val currentScreen by viewModel.currentScreen.collectAsStateWithLifecycle()
    val unreadAlertsCount by viewModel.unreadNotificationsCount.collectAsStateWithLifecycle()
    
    val context = LocalContext.current

    when (val screen = currentScreen) {
        is Screen.WebViewBrowser -> {
            // Retrieve bookmark state reactively
            var isWebBookmarked by remember { mutableStateOf(false) }
            val bookmarks by viewModel.bookmarksList.collectAsStateWithLifecycle()
            
            LaunchedEffect(screen.url, bookmarks) {
                isWebBookmarked = bookmarks.any { it.url == screen.url }
            }

            ForumWebView(
                url = screen.url,
                onBackToHome = { viewModel.navigateTo(Screen.Home) },
                isBookmarked = isWebBookmarked,
                onToggleBookmark = {
                    viewModel.toggleBookmark(screen.url, "صفحة تصفح تونيزيا سات")
                }
            )
        }
        else -> {
            Scaffold(
                bottomBar = {
                    NavigationBar(
                        modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars),
                        tonalElevation = 8.dp
                    ) {
                        NavigationBarItem(
                            selected = (currentScreen == Screen.Home),
                            onClick = { viewModel.navigateTo(Screen.Home) },
                            icon = { Icon(Icons.Default.Home, contentDescription = "Home") },
                            label = { Text("الرئيسية", style = TextStyleArabic()) }
                        )
                        NavigationBarItem(
                            selected = (currentScreen is Screen.WebViewBrowser),
                            onClick = { 
                                // Open default forums main board
                                viewModel.navigateTo(Screen.WebViewBrowser("https://www.tunisia-sat.com/forums/"))
                            },
                            icon = { Icon(Icons.Default.Search, contentDescription = "Fast Forum Browse") },
                            label = { Text("تصفح سريع", style = TextStyleArabic()) }
                        )
                        NavigationBarItem(
                            selected = (currentScreen == Screen.NotificationsLog),
                            onClick = { viewModel.navigateTo(Screen.NotificationsLog) },
                            icon = { 
                                BadgedBox(
                                    badge = {
                                        if (unreadAlertsCount > 0) {
                                            Badge {
                                                Text(
                                                    text = unreadAlertsCount.toString(),
                                                    style = TextStyleArabic().copy(fontSize = 10.sp)
                                                )
                                            }
                                        }
                                    }
                                ) {
                                    Icon(Icons.Default.Notifications, contentDescription = "Live Notifications")
                                }
                            },
                            label = { Text("التنبيهات", style = TextStyleArabic()) }
                        )
                        NavigationBarItem(
                            selected = (currentScreen == Screen.Bookmarks),
                            onClick = { viewModel.navigateTo(Screen.Bookmarks) },
                            icon = { Icon(Icons.Default.Favorite, contentDescription = "Bookmarks") },
                            label = { Text("المفضلة", style = TextStyleArabic()) }
                        )
                    }
                }
            ) { paddingValues ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues)
                ) {
                    when (currentScreen) {
                        Screen.Home -> HomeTab(viewModel = viewModel)
                        Screen.NotificationsLog -> NotificationsTab(viewModel = viewModel)
                        Screen.Bookmarks -> BookmarksTab(viewModel = viewModel)
                        else -> HomeTab(viewModel = viewModel)
                    }
                }
            }
        }
    }
}

// Global Text Style for Arabic typography
@Composable
fun TextStyleArabic() = LocalTextStyle.current.copy(
    textAlign = TextAlign.Right,
    fontSize = 13.sp
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeTab(viewModel: MainActivityViewModel) {
    val selectedSection by viewModel.selectedSection.collectAsStateWithLifecycle()
    val feedState by viewModel.feedState.collectAsStateWithLifecycle()
    
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(bottom = 16.dp)
    ) {
        // App Premium Header Card with Tunisian Branded Gradient
        item {
            HeaderCard(onTriggerInstantAlert = { viewModel.triggerInstantNotification() })
        }

        // Section header
        item {
            Text(
                text = "اختر منتدى لتصفحه سريعاً:",
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Right
                ),
                color = MaterialTheme.colorScheme.primary
            )
        }

        // Horizontal Grid of forum shortcuts
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(290.dp)
                    .padding(horizontal = 16.dp)
            ) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    userScrollEnabled = false
                ) {
                    items(viewModel.forumSections) { section ->
                        ForumSectionCard(
                            section = section,
                            isSelected = section.id == selectedSection.id,
                            onClick = { viewModel.selectSection(section) }
                        )
                    }
                }
            }
        }

        // Section feed header
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = { viewModel.fetchSelectedSectionFeed() }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("تحديث الآن", style = TextStyleArabic())
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh", modifier = Modifier.size(16.dp))
                    }
                }
                Text(
                    text = "آخر مستجدات: " + selectedSection.nameAr,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Right
                    )
                )
            }
        }

        // Live Feed parser handler
        when (val state = feedState) {
            is FeedState.Loading -> {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(40.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            is FeedState.Success -> {
                if (state.posts.isEmpty()) {
                    item {
                        EmptyStateView(
                            title = "لا توجد مواضيع حالياً",
                            description = "يرجى المحاولة مجدداً أو النقر على 'تحديث الآن'"
                        )
                    }
                } else {
                    items(state.posts) { post ->
                        ForumPostCard(
                            post = post,
                            onClick = { viewModel.navigateTo(Screen.WebViewBrowser(post.link)) }
                        )
                    }
                }
            }
            is FeedState.Error -> {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "فشل تحميل البيانات الحية: ${state.message}",
                                style = TextStyleArabic(),
                                color = MaterialTheme.colorScheme.error,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Button(onClick = { viewModel.fetchSelectedSectionFeed() }) {
                                Text("إعادة المحاولة", style = TextStyleArabic())
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun HeaderCard(onTriggerInstantAlert: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            Color(0xFF04549C), // Tunisia-Sat Marine Blue
                            Color(0xFF1E3A8A)  // Deep Blue
                        )
                    )
                )
                .padding(20.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.End
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Quick Action: triggers local android notification
                    Button(
                        onClick = onTriggerInstantAlert,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.tertiary),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.height(36.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("جرب تنبيه", style = TextStyleArabic().copy(fontSize = 11.sp, color = Color.White))
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(Icons.Default.Notifications, contentDescription = null, modifier = Modifier.size(14.dp), tint = Color.White)
                        }
                    }

                    // Flag/Crest Badge representation
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(Color.White)
                            .border(1.dp, Color(0xFFEF4444), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        // Minimalist crescent & star representation of Tunisian flag
                        Text(
                            text = "🇹🇳",
                            fontSize = 20.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = "تونيزيا سات",
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        textAlign = TextAlign.Right
                    )
                )

                Text(
                    text = "أبرز منتدى عربي تونسي للأخبار، الفضائيات، التكنولوجيا والرياضة، الآن متوفر بتصفح فائق السرعة وتنبيهات تفاعلية حية متوافقة بالكامل مع كافة الأجهزة.",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = Color.White.copy(alpha = 0.85f),
                        textAlign = TextAlign.Right,
                        lineHeight = 19.sp
                    ),
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        }
    }
}

private fun Modifier.size(dp: androidx.compose.ui.unit.Dp, tint: Color) = this.size(dp)

@Composable
fun ForumSectionCard(
    section: ForumSection,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val borderColor = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent
    val cardColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
    
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .height(60.dp)
            .border(2.dp, borderColor, RoundedCornerShape(16.dp))
            .clickable { onClick() },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = cardColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.End
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 10.dp),
                horizontalAlignment = Alignment.End
            ) {
                Text(
                    text = section.nameAr,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Right
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = section.category,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 9.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        textAlign = TextAlign.Right
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Decorative Brand Badge Icon
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(getSectionColor(section.id).copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = getSectionIcon(section.id),
                    contentDescription = null,
                    tint = getSectionColor(section.id),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
fun ForumPostCard(
    post: ForumPost,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clickable { onClick() },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalAlignment = Alignment.End
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = post.dateStr,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                    )
                )
                
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (post.isPinned) {
                        Surface(
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier.padding(end = 6.dp)
                        ) {
                            Text(
                                text = "مثبت",
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                style = TextStyleArabic().copy(fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                    
                    Surface(
                        color = getSectionColor(post.sectionId).copy(alpha = 0.12f),
                        contentColor = getSectionColor(post.sectionId),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = post.sectionName,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            style = TextStyleArabic().copy(fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = post.title,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    textAlign = TextAlign.Right
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurface
            )

            if (post.summary.isNotEmpty()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = post.summary,
                    style = MaterialTheme.typography.bodySmall.copy(
                        lineHeight = 15.sp,
                        textAlign = TextAlign.Right,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Start,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = post.author,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                )
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Default.Person,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

@Composable
fun NotificationsTab(viewModel: MainActivityViewModel) {
    val showSimulation by viewModel.isSimulationEnabled.collectAsStateWithLifecycle()
    val alertLogs by viewModel.notificationsLog.collectAsStateWithLifecycle()
    val subscribedList by viewModel.subscribedChannels.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp)
    ) {
        item {
            Text(
                text = "مركز التحكم بالإشعارات",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Right
                ),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp)
            )
        }

        // Live Alerts Configuration Dashboard Card
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalAlignment = Alignment.End
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Switch(
                            checked = showSimulation,
                            onCheckedChange = { viewModel.toggleSimulation() }
                        )
                        Text(
                            text = "جهاز محاكاة التنبيهات التلقائية",
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold)
                        )
                    }

                    Text(
                        text = "عند تفعيل المحاكاة، ستقوم المنظومة آليا بتنزيل تنبيهات جديدة في شريط الحالة بالهاتف كل دقيقة تقريباً لمحاكاة نشاط تصفح منتديات تونس الحقيقية.",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Right
                        ),
                        modifier = Modifier.padding(top = 8.dp)
                    )

                    Spacer(modifier = Modifier.height(16.dp))
                    HorizontalDivider()
                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = "اشترك في أقسامك المفضلة لتلقي تنبيهاتها:",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                        modifier = Modifier.padding(bottom = 8.dp)
                    )

                    // Subscriptions checklist
                    viewModel.forumSections.take(6).forEach { section ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(40.dp)
                                .clickable { viewModel.toggleChannelSubscription(section.id) },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.End
                        ) {
                            Text(text = section.nameAr, style = TextStyleArabic())
                            Spacer(modifier = Modifier.width(12.dp))
                            Checkbox(
                                checked = subscribedList.contains(section.id),
                                onCheckedChange = { viewModel.toggleChannelSubscription(section.id) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Button(
                        onClick = { viewModel.triggerInstantNotification() },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("تفعيل تنبيه تجريبي فوري 🔔", style = TextStyleArabic())
                        }
                    }
                }
            }
        }

        // Title logs
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (alertLogs.isNotEmpty()) {
                    TextButton(onClick = { viewModel.clearNotificationHistory() }) {
                        Text(
                            text = "مسح السجل",
                            style = TextStyleArabic().copy(color = MaterialTheme.colorScheme.error)
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.width(1.dp))
                }
                Text(
                    text = "سجل التنبيهات المستلمة:",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
            }
        }

        // Alerts history list
        if (alertLogs.isEmpty()) {
            item {
                EmptyStateView(
                    title = "لا توجد تنبيهات مسجلة",
                    description = "تفاعل مع التطبيق أو انقر على 'تفعيل تنبيه تجريبي فوري'"
                )
            }
        } else {
            items(alertLogs) { alert ->
                NotificationRowCard(
                    alert = alert,
                    onMarkRead = { viewModel.markNotificationAsRead(alert.id) },
                    onViewInBrowser = {
                        viewModel.markNotificationAsRead(alert.id)
                        viewModel.navigateTo(Screen.WebViewBrowser(alert.postUrl))
                    }
                )
            }
        }
    }
}

@Composable
fun NotificationRowCard(
    alert: NotificationEntity,
    onMarkRead: () -> Unit,
    onViewInBrowser: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .clickable { onViewInBrowser() },
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (alert.isRead) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalAlignment = Alignment.End
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // If unread, display badge indication
                if (!alert.isRead) {
                    TextButton(onClick = onMarkRead) {
                        Text("تعليم كمقروء", style = TextStyleArabic().copy(fontSize = 11.sp, color = MaterialTheme.colorScheme.primary))
                    }
                } else {
                    Spacer(modifier = Modifier.width(1.dp))
                }

                Surface(
                    color = getSectionColor(alert.sectionId).copy(alpha = 0.12f),
                    contentColor = getSectionColor(alert.sectionId),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = "منتدى " + when(alert.sectionId) {
                            "satellites" -> "الفضائيات"
                            "sports" -> "الرياضة"
                            "news" -> "الأخبار"
                            "iptv" -> "IPTV"
                            "phones" -> "الهواتف"
                            else -> "العام"
                        },
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        style = TextStyleArabic().copy(fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = alert.title,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    textAlign = TextAlign.Right
                ),
                color = if (alert.isRead) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f) else MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = alert.message,
                style = MaterialTheme.typography.bodySmall.copy(
                    textAlign = TextAlign.Right,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "انقر لتصفح الموضوع مباشرة وسريعاً ⬅",
                style = TextStyleArabic().copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            )
        }
    }
}

@Composable
fun BookmarksTab(viewModel: MainActivityViewModel) {
    val bookmarks by viewModel.bookmarksList.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp)
    ) {
        item {
            Text(
                text = "المواضيع المحفوظة والمفضلة",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Right
                ),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp)
            )
        }

        if (bookmarks.isEmpty()) {
            item {
                EmptyStateView(
                    title = "مجلتك المفضلة فارغة حالياً",
                    description = "أثناء تصفحك لأي موضوع بالمنتدى، انقر على زر النجمة الفوقي لحفظه هنا والرجوع إليه بسرعة فائقة في أي وقت."
                )
            }
        } else {
            items(bookmarks) { bookmark ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(onClick = { viewModel.toggleBookmark(bookmark.url, bookmark.title) }) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Delete bookmark",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 8.dp, end = 4.dp),
                            horizontalAlignment = Alignment.End
                        ) {
                            Text(
                                text = bookmark.title,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    textAlign = TextAlign.Right
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = bookmark.url,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.primary,
                                    textAlign = TextAlign.Right
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .clickable { viewModel.navigateTo(Screen.WebViewBrowser(bookmark.url)) }
                                    .padding(top = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun EmptyStateView(
    title: String,
    description: String,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Default.Info,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                modifier = Modifier.size(40.dp)
            )
            
            Spacer(modifier = Modifier.height(8.dp))
            
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
            )
            
            Spacer(modifier = Modifier.height(4.dp))
            
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall.copy(
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                ),
                lineHeight = 16.sp
            )
        }
    }
}

// Utility icon mapping using accessible core vector icons
fun getSectionIcon(id: String): androidx.compose.ui.graphics.vector.ImageVector {
    return when (id) {
        "satellites" -> Icons.Default.Send
        "iptv" -> Icons.Default.PlayArrow
        "news" -> Icons.Default.Info
        "sports" -> Icons.Default.Star
        "phones" -> Icons.Default.Phone
        "general" -> Icons.Default.Email
        "computers" -> Icons.Default.Settings
        else -> Icons.Default.Add
    }
}

fun getSectionColor(id: String): Color {
    return when (id) {
        "satellites" -> Color(0xFF04549C) // Branded Marine Blue
        "iptv" -> Color(0xFF0D9488)      // Teal
        "news" -> Color(0xFF10B981)      // Emerald
        "sports" -> Color(0xFFDC2626)    // Red
        "phones" -> Color(0xFFF59E0B)    // Amber
        "general" -> Color(0xFF8B5CF6)   // Purple
        "computers" -> Color(0xFF3B82F6) // Slate Blue
        else -> Color(0xFF4B5563)        // Gray
    }
}
