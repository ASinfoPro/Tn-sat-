package com.example.ui

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.*
import com.example.data.database.BookmarkEntity
import com.example.data.database.ForumRepository
import com.example.data.database.NotificationEntity
import com.example.utils.NotificationHelper
import com.example.utils.RssParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.UUID

sealed interface Screen {
    object Home : Screen
    data class WebViewBrowser(val url: String) : Screen
    object NotificationsLog : Screen
    object Bookmarks : Screen
}

sealed interface FeedState {
    object Loading : FeedState
    data class Success(val posts: List<ForumPost>) : FeedState
    data class Error(val message: String) : FeedState
}

class MainActivityViewModel(
    private val repository: ForumRepository,
    private val appContext: Context
) : ViewModel() {

    private val TAG = "MainActivityViewModel"

    // Visual Navigation States
    private val _currentScreen = MutableStateFlow<Screen>(Screen.Home)
    val currentScreen: StateFlow<Screen> = _currentScreen.asStateFlow()

    // Forums & Channels
    val forumSections = listOf(
        ForumSection(
            id = "satellites",
            nameAr = "منتدى الفضائيات والريسيفرات",
            nameEn = "Satellites & Receivers",
            description = "ترددات قنوات النايل سات واسترا، ملفات قنوات، والتحليلات وشروحات الريسيفرات",
            url = "https://www.tunisia-sat.com/forums/forums/13/",
            iconName = "settings_input_composite",
            category = "الفضائيات والشبكات"
        ),
        ForumSection(
            id = "iptv",
            nameAr = "شيرنج وأجهزة الـ IPTV",
            nameEn = "Sharing & IPTV Servers",
            description = "متابعة خوادم البث المباشر التفاعلي وتحديثات الشيرنج وسيرفرات تونس الكبرى",
            url = "https://www.tunisia-sat.com/forums/forums/426/",
            iconName = "tv",
            category = "الفضائيات والشبكات"
        ),
        ForumSection(
            id = "news",
            nameAr = "منتدى الأخبار المحلية والعالمية",
            nameEn = "Local & World News",
            description = "تغطية مباشرة لأخبار الساحة الوطنية التونسية والاقتصادية والسياسية",
            url = "https://www.tunisia-sat.com/forums/forums/20/",
            iconName = "newspaper",
            category = "الأخبار والمجتمع"
        ),
        ForumSection(
            id = "sports",
            nameAr = "المنتدى الرياضي",
            nameEn = "Sports Forum",
            description = "أخبار الرابطة المحترفة الأولى، تحليلات الكان ومباريات الكؤوس ومشاركات التونسيين",
            url = "https://www.tunisia-sat.com/forums/forums/19/",
            iconName = "sports_soccer",
            category = "الرياضة والألعاب"
        ),
        ForumSection(
            id = "phones",
            nameAr = "منتدى الهواتف الجوالة",
            nameEn = "Mobile Phones",
            description = "شروحات فك التشفير والتفليش للأندرويد، الآيفون، والتطبيقات والتعريبات الشائعة",
            url = "https://www.tunisia-sat.com/forums/forums/15/",
            iconName = "phone_android",
            category = "التقنية والتعليم"
        ),
        ForumSection(
            id = "general",
            nameAr = "المنتدى العام",
            nameEn = "General Forum",
            description = "مقالات حرة ومناقشات مجتمعية تهم المواطن ومختلف الشؤون الثقافية",
            url = "https://www.tunisia-sat.com/forums/forums/16/",
            iconName = "forum",
            category = "الأخبار والمجتمع"
        ),
        ForumSection(
            id = "computers",
            nameAr = "منتدى الكمبيوتر والإنترنت",
            nameEn = "PC & Internet Support",
            description = "حلول الويندوز ولينكس، لغات البرمجة والشبكات ونقاش عروض مزودي الإنترنت تونس",
            url = "https://www.tunisia-sat.com/forums/forums/14/",
            iconName = "computer",
            category = "التقنية والتعليم"
        ),
        ForumSection(
            id = "business",
            nameAr = "منتدى المعاملات التجارية",
            nameEn = "Trade & Commerce",
            description = "شراء وبيع الهواتف، السيارات، العقارات والخدمات الرقمية بالدينار التونسي",
            url = "https://www.tunisia-sat.com/forums/forums/17/",
            iconName = "shopping_cart",
            category = "العمل والتبادل"
        )
    )

    private val _selectedSection = MutableStateFlow(forumSections.first())
    val selectedSection: StateFlow<ForumSection> = _selectedSection.asStateFlow()

    // Forum feed content list
    private val _feedState = MutableStateFlow<FeedState>(FeedState.Loading)
    val feedState: StateFlow<FeedState> = _feedState.asStateFlow()

    // Reactive Bookmarks from Room database
    val bookmarksList: StateFlow<List<BookmarkEntity>> = repository.bookmarks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Reactive Notifications count and list from Room
    val notificationsLog: StateFlow<List<NotificationEntity>> = repository.notifications
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val unreadNotificationsCount: StateFlow<Int> = repository.notifications
        .map { list -> list.count { !it.isRead } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    // Notification Preferences: Subscribed channels of notifications
    private val _subscribedChannels = MutableStateFlow<Set<String>>(
        setOf("satellites", "news", "sports") // default active channels
    )
    val subscribedChannels: StateFlow<Set<String>> = _subscribedChannels.asStateFlow()

    // Notification Simulator settings
    private val _isSimulationEnabled = MutableStateFlow(true)
    val isSimulationEnabled: StateFlow<Boolean> = _isSimulationEnabled.asStateFlow()

    init {
        // Fetch feed on start
        fetchSelectedSectionFeed()

        // Background simulation logic to continuously populate alerts
        viewModelScope.launch(Dispatchers.Default) {
            simulateLiveNotifications()
        }
    }

    fun navigateTo(screen: Screen) {
        _currentScreen.value = screen
    }

    fun selectSection(section: ForumSection) {
        _selectedSection.value = section
        fetchSelectedSectionFeed()
    }

    fun fetchSelectedSectionFeed() {
        val section = _selectedSection.value
        _feedState.value = FeedState.Loading
        
        viewModelScope.launch(Dispatchers.IO) {
            try {
                // Try to load Xenforo RSS feed. Xenforo provides RSS for a forum section at: url + "index.rss"
                val rssUrl = if (section.url.endsWith("/")) "${section.url}index.rss" else "${section.url}/index.rss"
                
                Log.d(TAG, "Fetching feed from URL: $rssUrl")
                val result = RssParser.fetchFeed(rssUrl, section.id, section.nameAr)
                _feedState.value = FeedState.Success(result)
            } catch (e: Exception) {
                // Gracefully fall back
                val fallback = RssParser.getFallbackData(section.id, section.nameAr)
                _feedState.value = FeedState.Success(fallback)
            }
        }
    }

    // Toggle subscription to notifications from specific sections
    fun toggleChannelSubscription(sectionId: String) {
        val current = _subscribedChannels.value.toMutableSet()
        if (current.contains(sectionId)) {
            current.remove(sectionId)
        } else {
            current.add(sectionId)
        }
        _subscribedChannels.value = current
    }

    // Toggle simulation setting altogether
    fun toggleSimulation() {
        _isSimulationEnabled.value = !_isSimulationEnabled.value
    }

    // Bookmarking features
    fun toggleBookmark(url: String, title: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val isCurrentlyBookmarked = bookmarksList.value.any { it.url == url }
            if (isCurrentlyBookmarked) {
                repository.removeBookmark(url)
            } else {
                repository.addBookmark(url, title)
            }
        }
    }

    fun isBookmarked(url: String): Flow<Boolean> {
        return repository.isBookmarked(url)
    }

    fun markNotificationAsRead(id: String) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.markNotificationRead(id)
        }
    }

    fun clearNotificationHistory() {
        viewModelScope.launch(Dispatchers.IO) {
            repository.clearHistory()
        }
    }

    // Simulate incoming direct push notifications
    private suspend fun simulateLiveNotifications() {
        // Wait 10 seconds empty delay on start
        delay(12000)
        
        val titlesAndMessages = listOf(
            Triple("تحديث ترددات جديد لعام 2026", "حصري: ظهور باقة قنوات عربية جديدة على القمر الصناعي يوتلسات وترددات النايل سات كاملة.", "satellites"),
            Triple("مباراة المنتخب التونسي المرتقبة", "عاجل: الكشف عن قائمة المدرب والمستدعين لمواجهات تصفيات المونديال الأسبوع المقبل.", "sports"),
            Triple("خبر عاجل بالجمهورية التونسية", "وزير المالية يعلن عن إجراءات استثنائية لدعم تملك الشباب للمشاريع التكنولوجية الصغرى.", "news"),
            Triple("تحديث تطبيق IPTV مجاني ومثالي", "طرح تحديث جديد لسيرفر البث لمشاهدة دوري الأبطال والدوري التونسي بدون باقات مدفوعة.", "iptv"),
            Triple("تخطي حماية الهاتف الأكثر شيوعاً في تونس", "تعانق حيازة هاتف محمي؟ شرح مبسط لتخطي حساب جوجل لهواتف سامسونج 2026.", "phones"),
            Triple("تنويه هام من إدارة المنتديات", "ترقيات برمجية سريعة قادمة لتسهيل كتابة المواضيع والردود للهواتف الذكية قريباً.", "general")
        )

        var index = 0
        while (true) {
            if (_isSimulationEnabled.value) {
                val activeItems = titlesAndMessages.filter { _subscribedChannels.value.contains(it.third) }
                if (activeItems.isNotEmpty()) {
                    val alert = activeItems[index % activeItems.size]
                    val randomId = UUID.randomUUID().toString()

                    // Ensure matching section
                    val matchedSection = forumSections.firstOrNull { it.id == alert.third }
                    val targetUrl = matchedSection?.url ?: "https://www.tunisia-sat.com/forums/"

                    // Save to Room
                    repository.addNotification(
                        id = randomId,
                        title = alert.first,
                        message = alert.second,
                        sectionId = alert.third,
                        postUrl = targetUrl
                    )

                    // Post to system tray
                    NotificationHelper.showNotification(
                        context = appContext,
                        title = "تنبيه منتدى تونس: " + alert.first,
                        message = alert.second,
                        sectionId = alert.third,
                        postUrl = targetUrl
                    )
                    
                    index++
                }
            }
            // Delay 50 seconds before firing next mock notification (standard background interval simulation)
            delay(50000)
        }
    }

    fun triggerInstantNotification() {
        viewModelScope.launch(Dispatchers.Default) {
            val alerts = listOf(
                Triple("خبر عاجل وطارئ", "منتدى تونس للأخبار: تطبيقنا يدعم الآن التصفح السريع والكامل مع معالجات ARM7 بامتياز!", "news"),
                Triple("جديد شيرنج وسوفتويرات ستارسات 2026", "تحديث فوري لملف القنوات لأجهزة Starsat لفك التشفير وتثبيت الفايد لشهر ماي 2026.", "satellites"),
                Triple("عاجل بالرابطة التونسية لكرة القدم", "استبعاد رسمي وتغيير ملعب ديربي العاصمة وإعلان القرعة النهائية للجمهور التونسي.", "sports")
            )
            val selected = alerts.random()
            val matchedSection = forumSections.firstOrNull { it.id == selected.third }
            val targetUrl = matchedSection?.url ?: "https://www.tunisia-sat.com/forums/"
            val uuid = UUID.randomUUID().toString()

            // Save to database
            repository.addNotification(
                id = uuid,
                title = selected.first,
                message = selected.second,
                sectionId = selected.third,
                postUrl = targetUrl
            )

            // Post system tray alert
            NotificationHelper.showNotification(
                context = appContext,
                title = "تنبيه مباشر: " + selected.first,
                message = selected.second,
                sectionId = selected.third,
                postUrl = targetUrl
            )
        }
    }
}
