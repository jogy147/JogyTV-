package de.jogy.tv

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.content.res.ColorStateList
import android.os.Build
import android.os.SystemClock
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import java.security.MessageDigest
import android.view.*
import android.widget.*
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.util.VLCVideoLayout
import java.io.*
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private val bg = Color.rgb(13,21,29); private val panel = Color.rgb(22,35,46)
    private val mint = Color.rgb(82,226,194); private val muted = Color.rgb(164,184,199)
    private val focusYellow = Color.rgb(255,221,64)
    private val activeFill = Color.rgb(20,83,73)
    private val ui = Handler(Looper.getMainLooper()); private val worker = Executors.newSingleThreadExecutor()
    private val profileIndex by lazy { getSharedPreferences("jogytv_profiles", MODE_PRIVATE) }
    private val profileId by lazy { profileIndex.getString("active","default").orEmpty().takeIf{it.matches(Regex("[a-z0-9-]{1,48}"))}?:"default" }
    private val prefs by lazy { getSharedPreferences(if(profileId=="default")"jogytv" else "jogytv_source_"+profileId, MODE_PRIVATE) }
    private val profileFiles by lazy { if(profileId=="default")filesDir else File(filesDir,"sources/"+profileId).apply{mkdirs()} }
    private val profileCache by lazy { if(profileId=="default")cacheDir else File(cacheDir,"sources/"+profileId).apply{mkdirs()} }
    private fun profileName(id:String)=profileIndex.getString("name_"+id,if(id=="default")"Standard" else "IPTV").orEmpty()
    private var autoRefreshHours=24
    private fun hiddenGroups(kind:MediaKind=section)=prefs.getStringSet("hidden_"+kind.name,emptySet()).orEmpty()
    private fun pinnedGroups(kind:MediaKind=section):List<String> = try{com.google.gson.Gson().fromJson(prefs.getString("pinned_"+kind.name,"[]"),Array<String>::class.java)?.toList().orEmpty()}catch(_:Exception){emptyList()}
    private lateinit var root: LinearLayout; private lateinit var bar: LinearLayout; private lateinit var body: LinearLayout
    private lateinit var sectionBar: LinearLayout; private lateinit var listHeading: TextView
    private lateinit var importBanner: LinearLayout; private lateinit var importText: TextView; private lateinit var importProgress: ProgressBar
    private var importNoticeActive=false; private var hideImportNotice:Runnable?=null
    private val sectionButtons = mutableMapOf<MediaKind, Button>()
    private var section = MediaKind.LIVE; private var sectionItems = emptyList<Channel>()
    private var lastImport = "Noch keine Playlist geladen."
    private var preferredGroup = "DE"
    private var cacheMs = 1500
    private var audioDelayMs = 0
    private var activeSearch = false
    private lateinit var groups: ListView; private lateinit var channels: ListView; private lateinit var video: VLCVideoLayout
    private lateinit var detail: LinearLayout; private lateinit var title: TextView; private lateinit var status: TextView; private lateinit var help: TextView
    private lateinit var playbackOverlay: LinearLayout; private lateinit var playbackTime: TextView; private lateinit var playbackHint: TextView; private lateinit var playbackProgress: ProgressBar
    private var overlayHide:Runnable?=null; private var overlayTick:Runnable?=null
    private var pendingSeek:Long?=null; private var lastSeekAt=0L; private var vodPaused=false
    private var playbackNotice:String?=null
    private val fullKeys=mutableSetOf<Int>()
    private lateinit var seriesAction:LinearLayout;private lateinit var seriesActionTitle:TextView;private lateinit var seriesActionText:TextView;private lateinit var seriesActionProgress:ProgressBar
    private var introSkipSeconds=60;private var autoplayNext=true;private var nextCountdownSeconds=10
    private var introUsed=false;private var nextEpisode:Channel?=null;private var nextDeadline:Long?=null
    private var lastSeriesTime=0L;private var lastSeriesDuration=0L
    private var playbackGeneration=0
    private val seriesTicker=object:Runnable{
        override fun run(){if(active&&full&&isSeriesEpisode()){val generation=playbackGeneration;updateSeriesAction();if(generation==playbackGeneration&&(!userStop||nextEpisode!=null))ui.postDelayed(this,500L)}}
    }
    private lateinit var guideButton:Button;@Volatile private var guideToken=0
    private lateinit var setup: Button; private lateinit var groupAdapter: RowAdapter; private lateinit var channelAdapter: RowAdapter; private lateinit var cardAdapter: CardAdapter
    private var all = emptyList<Channel>(); private var shown = emptyList<Channel>(); private var groupNames = listOf("Alle Sender")
    private var groupIndex = 0; private var current: Channel? = null; private var full = false; private var active = false; @Volatile private var loading = false
    private var lib: LibVLC? = null; private var player: MediaPlayer? = null; private var server: SetupServer? = null
    private var attempts = 0; private var retry: Runnable? = null; private var search = ""; private var userStop = false
    private val favorites = linkedSetOf<String>()
    private val history by lazy { WatchHistory(prefs.getString("watchHistory","").orEmpty()) }
    private var resumePending:Long?=null
    private var resumeUntil=0L
    private var lastVodPosition=0L;private var lastVodDuration=0L
    private var lastHistoryWrite=0L
    private var aspectChoice=0
    private val historyTicker=object:Runnable{
        override fun run(){if(active&&isVod()&&!userStop){sampleHistory();ui.postDelayed(this,1000L)}}
    }
    private val continueGroup="▶ Weiterschauen"
    private val recentGroup="Zuletzt gesehen"
    private val epgWorker=Executors.newSingleThreadExecutor();private val artWorker=Executors.newSingleThreadExecutor();private val cardInfoWorker=Executors.newSingleThreadExecutor()
    private lateinit var epgPanel:LinearLayout;private lateinit var epgText:TextView;private lateinit var epgProgress:ProgressBar
    private var episodeSeries:Channel?=null;private var episodes=emptyList<Channel>()
    private var returnGroup=0;private var returnSearch="";private var returnActiveSearch=false;private var returnPosition=0
    private var episodePosition=0;private var artBusy=false;private var infoBusy=false
    private var cardGeneration=0;private var cardWork:Runnable?=null
    private val artFailures=LruCache<String,Long>(96);private val infoCache=LruCache<String,CardMetadata>(96)
    private val infoFailures=LruCache<String,Long>(96)
    private val artCache=object:LruCache<String,Bitmap>(4*1024*1024){override fun sizeOf(key:String,value:Bitmap)=value.byteCount}
    private var programme=emptyList<Programme>();private var epgMessage="";@Volatile private var epgToken=0;private var epgLastRequest=0L
    private var epgHeaderUrl:String?=null;private var epgXmlCachedUrl:String?=null
    private val epgCache=object:LinkedHashMap<String,Pair<Long,List<Programme>>>(32,0.75f,true){override fun removeEldestEntry(eldest:MutableMap.MutableEntry<String,Pair<Long,List<Programme>>>?)=size>48}
    private val epgTicker=object:Runnable{override fun run(){if(active){renderEpg();current?.takeIf{it.kind==MediaKind.LIVE&&!full&&SystemClock.elapsedRealtime()-epgLastRequest>=300000}?.let{loadEpg(it)};ui.postDelayed(this,30000)}}}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState); window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); immersive()
        preferredGroup=prefs.getString("preferredGroup","DE") ?: "DE"; cacheMs=prefs.getInt("cacheMs",1500); favorites.addAll(prefs.getStringSet("favorites", emptySet()).orEmpty()); lastImport=prefs.getString("lastImport",lastImport) ?: lastImport
        aspectChoice=prefs.getInt("aspectChoice",0).coerceIn(0,3);autoRefreshHours=prefs.getInt("autoRefreshHours",24).takeIf{it in listOf(0,12,24,48)}?:24
        introSkipSeconds=EpisodePlayback.skipSetting(prefs.getInt("introSkipSeconds",60));autoplayNext=prefs.getBoolean("autoplayNext",true);nextCountdownSeconds=EpisodePlayback.countdownSetting(prefs.getInt("nextCountdownSeconds",10))
        buildUI(); loadCached()
    }
    private fun immersive() { window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY }
    override fun onWindowFocusChanged(hasFocus: Boolean) { super.onWindowFocusChanged(hasFocus); if(hasFocus) immersive() }
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun text(value: String, size: Float, color: Int = Color.WHITE) = TextView(this).apply { text = value; textSize = size; setTextColor(color); gravity = Gravity.CENTER_VERTICAL }
    private fun box(horizontal: Boolean = false) = LinearLayout(this).apply { orientation = if(horizontal) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL }
    private fun round(color: Int, radius: Int = 8, stroke: Int? = null) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(radius).toFloat(); if(stroke != null) setStroke(dp(3), stroke)
    }
    private fun focusDrawable(normal:Int, focused:Int, markActive:Boolean=false):StateListDrawable = StateListDrawable().apply {
        if(markActive){
            // The chosen section keeps its green fill even while the remote focus is elsewhere.
            addState(intArrayOf(android.R.attr.state_activated,android.R.attr.state_enabled,android.R.attr.state_window_focused,android.R.attr.state_pressed),round(activeFill,stroke=focusYellow))
            addState(intArrayOf(android.R.attr.state_activated,android.R.attr.state_enabled,android.R.attr.state_window_focused,android.R.attr.state_focused),round(activeFill,stroke=focusYellow))
            addState(intArrayOf(android.R.attr.state_activated),round(activeFill))
        }
        addState(intArrayOf(android.R.attr.state_enabled,android.R.attr.state_window_focused,android.R.attr.state_pressed),round(focused,stroke=focusYellow))
        addState(intArrayOf(android.R.attr.state_enabled,android.R.attr.state_window_focused,android.R.attr.state_focused),round(focused,stroke=focusYellow))
        addState(intArrayOf(),round(normal))
    }
    private fun disableSystemFocus(view:View){if(Build.VERSION.SDK_INT>=26)view.defaultFocusHighlightEnabled=false}
    private fun configureFocusList(list:ListView){
        // Native ListView draws its selector at the D-pad position, independently of the chosen group.
        list.selector=focusDrawable(Color.TRANSPARENT,Color.argb(26,255,221,64))
        list.setDrawSelectorOnTop(true);disableSystemFocus(list)
    }
    private fun styleButton(b:Button){
        b.background=focusDrawable(panel,Color.rgb(52,49,26));b.setTextColor(Color.WHITE)
        disableSystemFocus(b)
    }
    private fun button(label: String, action: () -> Unit) = Button(this).apply {
        text=label;isAllCaps=false;textSize=14f;styleButton(this);isFocusable=true
        setPadding(dp(12),0,dp(12),0);setOnClickListener{action()}
    }
    private fun decorateDialog(dialog:AlertDialog){
        dialog.listView?.let{configureFocusList(it)}
        for(which in listOf(AlertDialog.BUTTON_POSITIVE,AlertDialog.BUTTON_NEGATIVE,AlertDialog.BUTTON_NEUTRAL)){
            dialog.getButton(which)?.let{styleButton(it)}
        }
        fun fields(view:View){
            when(view){
                is RadioButton -> {view.background=focusDrawable(Color.TRANSPARENT,Color.rgb(52,49,26));disableSystemFocus(view)}
                is EditText -> view.backgroundTintList=ColorStateList(arrayOf(intArrayOf(android.R.attr.state_focused),intArrayOf()),intArrayOf(focusYellow,muted))
            }
            if(view is ViewGroup)for(i in 0 until view.childCount)fields(view.getChildAt(i))
        }
        dialog.window?.decorView?.let{fields(it)}
    }
    private inner class TvDialogBuilder:AlertDialog.Builder(this@MainActivity){
        override fun show():AlertDialog=super.show().also{decorateDialog(it)}
    }
    private fun AlertDialog.showTv(){show();decorateDialog(this)}
    private fun showImportStage(message:String){
        hideImportNotice?.let{ui.removeCallbacks(it)};hideImportNotice=null
        importNoticeActive=true;importText.text=message;importText.setTextColor(Color.WHITE)
        importProgress.visibility=View.VISIBLE;importBanner.visibility=if(full)View.GONE else View.VISIBLE
    }
    private fun finishImportNotice(message:String,success:Boolean){
        hideImportNotice?.let{ui.removeCallbacks(it)}
        importNoticeActive=true;importText.text=message;importText.setTextColor(if(success)mint else focusYellow)
        importProgress.visibility=View.GONE;importBanner.visibility=if(full)View.GONE else View.VISIBLE
        hideImportNotice=Runnable{importNoticeActive=false;importBanner.visibility=View.GONE;hideImportNotice=null}
        ui.postDelayed(hideImportNotice!!,if(success)5000L else 8000L)
    }
    private fun buildUI() {
        root = box().apply { setBackgroundColor(bg); setPadding(dp(30),dp(16),dp(30),dp(16)) }; setContentView(root)
        bar = box(true).apply { gravity = Gravity.CENTER_VERTICAL }; root.addView(bar, LinearLayout.LayoutParams(-1,dp(54)))
        val logo = text(if(profileId=="default")"JogyTV" else "JogyTV · "+profileName(profileId),24f,mint).apply { setTypeface(null,Typeface.BOLD);maxLines=1;ellipsize=android.text.TextUtils.TruncateAt.END }; bar.addView(logo, LinearLayout.LayoutParams(0,-1,1f))
        guideButton=button("TV-Guide"){guideDialog()};bar.addView(guideButton);bar.addView(button("Suche") { searchDialog() }); bar.addView(button("Aktualisieren") { refresh() }); setup = button("Einrichtung") { setupDialog() }; bar.addView(setup)
        importBanner=box(true).apply{gravity=Gravity.CENTER_VERTICAL;setBackgroundColor(panel);setPadding(dp(12),0,dp(12),0);visibility=View.GONE;isFocusable=false}
        importProgress=ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal).apply{isIndeterminate=true;indeterminateTintList=ColorStateList.valueOf(focusYellow);isFocusable=false}
        importBanner.addView(importProgress,LinearLayout.LayoutParams(dp(110),dp(12)).apply{rightMargin=dp(12)})
        importText=text("",14f).apply{maxLines=1;ellipsize=android.text.TextUtils.TruncateAt.END;isFocusable=false}
        importBanner.addView(importText,LinearLayout.LayoutParams(0,-1,1f));root.addView(importBanner,LinearLayout.LayoutParams(-1,dp(42)))
        sectionBar = box(true).apply { gravity = Gravity.CENTER_VERTICAL }; root.addView(sectionBar,LinearLayout.LayoutParams(-1,dp(46)))
        MediaKind.values().forEach { kind ->
            val b = button(kind.label) { selectSection(kind) }.apply{background=focusDrawable(panel,Color.rgb(52,49,26),markActive=true);setPadding(dp(12),0,dp(12),0)}; sectionButtons[kind]=b
            val lp=LinearLayout.LayoutParams(0,-1,1f).apply { rightMargin=dp(6) }; sectionBar.addView(b,lp)
        }
        updateSectionButtons()
        // Full-width location line replaces the old narrow column headings.
        listHeading=text("Live-TV › Alle Sender",16f,mint).apply{setTypeface(null,Typeface.BOLD);maxLines=1;ellipsize=android.text.TextUtils.TruncateAt.END;setPadding(dp(10),0,dp(10),0);isFocusable=false}
        root.addView(listHeading,LinearLayout.LayoutParams(-1,dp(32)))
        body = box(true); root.addView(body,LinearLayout.LayoutParams(-1,0,1f))
        val groupPane=box().apply { setPadding(0,dp(8),dp(10),0) }; body.addView(groupPane, LinearLayout.LayoutParams(0,-1,0.32f))
        groups=ListView(this).apply { configureFocusList(this); divider=null; isFocusable=true;contentDescription="Gruppen" }; groupPane.addView(groups,LinearLayout.LayoutParams(-1,0,1f)); groupAdapter=RowAdapter(groupNames, twoLines=true); groups.adapter=groupAdapter
        val channelPane=box().apply { setPadding(dp(8),dp(8),dp(10),0) }; body.addView(channelPane, LinearLayout.LayoutParams(0,-1,0.33f))
        channels=ListView(this).apply { configureFocusList(this); divider=null; isFocusable=true;contentDescription="Einträge" }; channelPane.addView(channels,LinearLayout.LayoutParams(-1,0,1f)); channelAdapter=RowAdapter(emptyList());cardAdapter=CardAdapter(); channels.adapter=channelAdapter
        detail=box().apply { setPadding(dp(10),dp(8),0,0) }; body.addView(detail, LinearLayout.LayoutParams(0,-1,0.35f))
        val videoFrame=FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }; detail.addView(videoFrame,LinearLayout.LayoutParams(-1,0,1f)); video=VLCVideoLayout(this); videoFrame.addView(video,FrameLayout.LayoutParams(-1,-1)); video.isFocusable=false
        playbackOverlay=box().apply{setPadding(dp(22),dp(12),dp(22),dp(14));setBackgroundColor(Color.argb(230,13,21,29));visibility=View.GONE;isFocusable=false}
        playbackTime=text("",18f).apply{maxLines=1;ellipsize=android.text.TextUtils.TruncateAt.END;setTypeface(null,Typeface.BOLD)}
        playbackOverlay.addView(playbackTime,LinearLayout.LayoutParams(-1,dp(34)))
        playbackProgress=ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal).apply{isIndeterminate=false;max=1000;progressTintList=ColorStateList.valueOf(focusYellow);isFocusable=false}
        playbackOverlay.addView(playbackProgress,LinearLayout.LayoutParams(-1,dp(14)))
        playbackHint=text("",13f,muted).apply{maxLines=2}
        playbackOverlay.addView(playbackHint,LinearLayout.LayoutParams(-1,dp(46)))
        videoFrame.addView(playbackOverlay,FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM))
        seriesAction=box().apply{background=round(panel,10,focusYellow);setPadding(dp(16),dp(12),dp(16),dp(12));visibility=View.GONE;isFocusable=false}
        seriesActionTitle=text("",18f,focusYellow).apply{maxLines=2;ellipsize=android.text.TextUtils.TruncateAt.END;setTypeface(null,Typeface.BOLD)}
        seriesActionText=text("",14f).apply{maxLines=3;ellipsize=android.text.TextUtils.TruncateAt.END}
        seriesActionProgress=ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal).apply{max=1000;progressTintList=ColorStateList.valueOf(focusYellow);visibility=View.GONE;isFocusable=false}
        seriesAction.addView(seriesActionTitle,LinearLayout.LayoutParams(-1,-2))
        seriesAction.addView(seriesActionText,LinearLayout.LayoutParams(-1,-2).apply{topMargin=dp(4)})
        seriesAction.addView(seriesActionProgress,LinearLayout.LayoutParams(-1,dp(9)).apply{topMargin=dp(5)})
        videoFrame.addView(seriesAction,FrameLayout.LayoutParams(dp(320),-2,Gravity.TOP or Gravity.END).apply{topMargin=dp(20);rightMargin=dp(20)})
        title=text("Kein Sender ausgewählt",20f).apply { setTypeface(null,Typeface.BOLD); maxLines=1; ellipsize=android.text.TextUtils.TruncateAt.END }; detail.addView(title,LinearLayout.LayoutParams(-1,dp(40)))
        status=text("Füge Deine IPTV-Quelle unter Einrichtung hinzu.",14f,muted);status.maxLines=3;status.ellipsize=android.text.TextUtils.TruncateAt.END;detail.addView(status,LinearLayout.LayoutParams(-1,dp(56)))
        epgPanel=box().apply{visibility=View.GONE}
        epgText=text("",13f,mint).apply{maxLines=3;ellipsize=android.text.TextUtils.TruncateAt.END}
        epgPanel.addView(epgText,LinearLayout.LayoutParams(-1,dp(58)))
        epgProgress=ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal).apply{isIndeterminate=false;max=1000;progressTintList=ColorStateList.valueOf(mint)}
        epgPanel.addView(epgProgress,LinearLayout.LayoutParams(-1,dp(9)))
        epgPanel.addView(button("Programm"){programmeDialog()},LinearLayout.LayoutParams(-1,dp(38)))
        detail.addView(epgPanel,LinearLayout.LayoutParams(-1,-2))
        val controls=box(true); detail.addView(controls,LinearLayout.LayoutParams(-1,dp(46)))
        fun previewButton(label:String, action:()->Unit):Button=button(label,action).apply{
            setPadding(dp(3),0,dp(3),0);textSize=13f;controls.addView(this,LinearLayout.LayoutParams(0,-1,1f))
        }
        previewButton("Vollbild"){if(current!=null)toggleFull()}
        previewButton("Favorit ☆"){current?.let{favorite(it)}}
        previewButton("Ton-Sync"){audioSyncDialog()}
        help=text("OK: Auswahl / Vollbild · Zurück: Übersicht",12f,muted); root.addView(help,LinearLayout.LayoutParams(-1,dp(28)))
        groups.setOnItemClickListener { _,_,p,_ -> groupIndex=p; search="";activeSearch=false;refreshGroupLabels();showGroup();focusResults() }
        groups.setOnItemLongClickListener { _,_,p,_ ->
            groupNames.getOrNull(p)?.let{g->if(episodeSeries==null&&p>=(if(section==MediaKind.LIVE)3 else 4))groupActions(g)else TvDialogBuilder().setTitle("Gruppe").setMessage(g).setPositiveButton("OK",null).show()}; true
        }
        channels.setOnItemClickListener { _,_,p,_ -> shown.getOrNull(p)?.let {
            if(it.seriesId.isNotBlank())openSeries(it,if(groupNames.getOrNull(groupIndex)==continueGroup)history.best(it,true) else null)
            else if(it.kind!=MediaKind.LIVE){episodePosition=p;startVod(it,groupNames.getOrNull(groupIndex)==continueGroup)}
            else if(current?.url == it.url && !userStop) toggleFull() else play(it)
        } }
        channels.onItemSelectedListener=object:AdapterView.OnItemSelectedListener{
            override fun onItemSelected(parent:AdapterView<*>?,view:View?,position:Int,id:Long){if(cardsMode()&&!full){episodePosition=position;scheduleCardWork()}}
            override fun onNothingSelected(parent:AdapterView<*>?){}
        }
        channels.setOnScrollListener(object:AbsListView.OnScrollListener{
            override fun onScrollStateChanged(view:AbsListView?,state:Int){if(cardsMode())scheduleCardWork()}
            override fun onScroll(view:AbsListView?,firstVisibleItem:Int,visibleItemCount:Int,totalItemCount:Int){if(cardsMode())scheduleCardWork()}
        })
        channels.setOnItemLongClickListener { _,_,p,_ -> shown.getOrNull(p)?.let { if(cardsMode())cardInfo(it) else favorite(it) }; true }
        setup.requestFocus()
    }
    private inner class RowAdapter(private var rows: List<String>, private val twoLines:Boolean=false) : BaseAdapter() {
        private var activeIndex=-1
        fun set(items: List<String>, selected:Int=-1) { rows=items; activeIndex=selected; notifyDataSetChanged() }
        override fun getCount()=rows.size; override fun getItem(position:Int)=rows[position]; override fun getItemId(position:Int)=position.toLong()
        override fun getView(position:Int,convertView:View?,parent:ViewGroup):View = (convertView as? TextView ?: text("",16f)).apply {
            layoutParams=AbsListView.LayoutParams(-1,dp(if(twoLines)48 else 44))
            minHeight=0
            textSize=if(twoLines)15f else 16f
            maxLines=if(twoLines)2 else 1
            ellipsize=android.text.TextUtils.TruncateAt.END
            val chosen=position==activeIndex
            text=rows[position]
            background=if(chosen)round(activeFill)else null
            setPadding(dp(10),0,dp(8),0)
            setTextColor(Color.WHITE)
            setTypeface(null,if(chosen)Typeface.BOLD else Typeface.NORMAL)
        }
    }
    private fun cardsMode()=section!=MediaKind.LIVE
    private fun cardData(ch:Channel)=CardMetadataTools.merge(ch,infoCache.get(ch.url))
    private inner class CardRow:LinearLayout(this@MainActivity){
        private val poster=ImageView(this@MainActivity).apply{scaleType=ImageView.ScaleType.FIT_CENTER;isFocusable=false}
        private val noPoster=text("Kein Bild",13f,muted).apply{gravity=Gravity.CENTER;isFocusable=false}
        private val heading=text("",17f).apply{setTypeface(null,Typeface.BOLD);maxLines=2;ellipsize=android.text.TextUtils.TruncateAt.END;gravity=Gravity.TOP}
        private val meta=text("",13f,mint).apply{maxLines=1;ellipsize=android.text.TextUtils.TruncateAt.END}
        private val summary=text("",14f,muted).apply{maxLines=3;ellipsize=android.text.TextUtils.TruncateAt.END;gravity=Gravity.TOP}
        var item:Channel?=null
            private set
        init{
            orientation=HORIZONTAL;gravity=Gravity.CENTER_VERTICAL;isFocusable=false
            descendantFocusability=ViewGroup.FOCUS_BLOCK_DESCENDANTS
            background=round(panel,10);setPadding(dp(10),dp(8),dp(12),dp(8))
            layoutParams=AbsListView.LayoutParams(-1,dp(126))
            val imageFrame=FrameLayout(this@MainActivity).apply{setBackgroundColor(bg);isFocusable=false}
            imageFrame.addView(poster,FrameLayout.LayoutParams(-1,-1));imageFrame.addView(noPoster,FrameLayout.LayoutParams(-1,-1))
            val screenDp=resources.displayMetrics.widthPixels/resources.displayMetrics.density
            addView(imageFrame,LinearLayout.LayoutParams(dp(if(screenDp<760)128 else 176),-1))
            val labels=box().apply{setPadding(dp(14),0,0,0);gravity=Gravity.CENTER_VERTICAL}
            labels.addView(heading,LinearLayout.LayoutParams(-1,-2))
            labels.addView(meta,LinearLayout.LayoutParams(-1,-2).apply{topMargin=dp(3);bottomMargin=dp(3)})
            labels.addView(summary,LinearLayout.LayoutParams(-1,0,1f))
            addView(labels,LinearLayout.LayoutParams(0,-1,1f))
        }
        fun bind(ch:Channel){
            item=ch;val data=cardData(ch)
            val watched=history.best(ch)
            heading.text=(if(ch.url in favorites)"★ " else "")+ch.name
            val progress=when {
                watched==null->""
                watched.completed&&ch.seriesId.isBlank()->"✓ Gesehen"
                history.canResume(watched)->(if(ch.seriesId.isNotBlank())watched.label+" · " else "")+"▶ "+CatalogTools.playbackTime(watched.position)+(if(watched.duration>0)" / "+CatalogTools.playbackTime(watched.duration) else "")
                ch.seriesId.isNotBlank()->"Zuletzt: "+watched.label
                else->""
            }
            meta.text=listOf(progress,data.meta).filter{it.isNotBlank()}.joinToString(" · ");meta.visibility=if(meta.text.isBlank())View.GONE else View.VISIBLE
            summary.text=data.description.ifBlank{if(ch.seriesId.isNotBlank())"OK: Staffeln und Folgen öffnen" else "Keine Beschreibung verfügbar"}
            val bitmap=if(data.image.isBlank())null else artCache.get(data.image)
            poster.setImageBitmap(bitmap);noPoster.visibility=if(bitmap==null)View.VISIBLE else View.GONE
            noPoster.text=if(data.image.isBlank()||recentFailure(artFailures,data.image))"Kein Bild" else "Bild wird geladen…"
        }
    }
    private inner class CardAdapter:BaseAdapter(){
        override fun getCount()=shown.size
        override fun getItem(position:Int)=shown[position]
        override fun getItemId(position:Int)=position.toLong()
        override fun getView(position:Int,convertView:View?,parent:ViewGroup):View=(convertView as? CardRow?:CardRow()).apply{bind(shown[position])}
    }
    private fun applyBrowseLayout(){
        val cards=cardsMode()
        val weights=if(full)floatArrayOf(0f,0f,1f)else if(cards)floatArrayOf(if(episodeSeries!=null) .18f else .26f,if(episodeSeries!=null) .82f else .74f,0f)else floatArrayOf(.32f,.33f,.35f)
        for(i in weights.indices){val pane=body.getChildAt(i);val lp=pane.layoutParams as LinearLayout.LayoutParams;lp.weight=weights[i];pane.layoutParams=lp;pane.visibility=if(weights[i]>0)View.VISIBLE else View.GONE}
        if(!full){
            val adapter:BaseAdapter=if(cards) cardAdapter else channelAdapter
            if(channels.adapter!==adapter)channels.adapter=adapter
            channels.divider=if(cards) android.graphics.drawable.ColorDrawable(bg) else null
            channels.dividerHeight=if(cards) dp(6) else 0
            help.text=if(cards)"OK: Öffnen / Abspielen · OK halten: Info und Favorit · Zurück: Übersicht" else "OK: Auswahl / Vollbild · Zurück: Übersicht"
        }
    }
    private fun refreshRows(){
        if(cardsMode())cardAdapter.notifyDataSetChanged()
        else channelAdapter.set(shown.map{(if(it.url in favorites)"★ " else "")+it.name})
        channels.setSelection(0)
        if(cardsMode())scheduleCardWork()
    }
    private fun recentFailure(cache:LruCache<String,Long>,key:String)=cache.get(key)?.let{SystemClock.elapsedRealtime()-it<300000}==true
    private fun visibleCards():List<Channel>{
        if(!active||full||!cardsMode()||channels.adapter!==cardAdapter)return emptyList()
        val cards=ArrayList<Channel>()
        for(i in 0 until channels.childCount){(channels.getChildAt(i) as? CardRow)?.item?.let{cards.add(it)}}
        val selected=shown.getOrNull(channels.selectedItemPosition)
        return cards.sortedBy{if(it.url==selected?.url)0 else 1}
    }
    private fun repaintCards(){
        if(!active||full||!cardsMode()||channels.adapter!==cardAdapter)return
        for(i in 0 until channels.childCount){(channels.getChildAt(i) as? CardRow)?.let{row->row.item?.let{row.bind(it)}}}
    }
    private fun scheduleCardWork(){
        cardWork?.let{ui.removeCallbacks(it)}
        if(!active||full||!cardsMode())return
        cardWork=Runnable{cardWork=null;loadVisibleCards()}
        ui.postDelayed(cardWork!!,180)
    }
    private fun loadVisibleCards(){
        val visible=visibleCards()
        if(visible.isEmpty())return
        val generation=cardGeneration
        // At most one artwork request and one metadata request at a time; no scrolling backlog.
        if(!artBusy){
            val image=visible.map{cardData(it).image}.firstOrNull{it.isNotBlank()&&artCache.get(it)==null&&!recentFailure(artFailures,it)}
            if(image!=null){
                artBusy=true
                artWorker.execute{
                    val file=File(profileCache,"card-art.tmp")
                    val bmp=try{
                        Epg.download(image,file,3L*1024*1024,short=true)
                        val bounds=BitmapFactory.Options().apply{inJustDecodeBounds=true};BitmapFactory.decodeFile(file.path,bounds)
                        if(bounds.outWidth<=0||bounds.outHeight<=0)throw IOException("Bild")
                        var sample=1;while(bounds.outWidth/sample>384||bounds.outHeight/sample>384)sample*=2
                        BitmapFactory.decodeFile(file.path,BitmapFactory.Options().apply{inSampleSize=sample;inPreferredConfig=Bitmap.Config.RGB_565})
                    }catch(_:Exception){null}finally{file.delete()}
                    ui.post{if(!isDestroyed){artBusy=false;if(generation==cardGeneration){if(bmp!=null)artCache.put(image,bmp)else artFailures.put(image,SystemClock.elapsedRealtime());repaintCards()};scheduleCardWork()}}
                }
            }
        }
        if(!infoBusy&&prefs.getBoolean("cacheApi",false)){
            val account=prefs.getString("cacheSource",null)?.let{XtreamAccount.fromLink(it)}
            val movie=visible.firstOrNull{it.kind==MediaKind.MOVIE&&(it.description.isBlank()||it.meta.isBlank()||it.image.isBlank())&&infoCache.get(it.url)==null&&!recentFailure(infoFailures,it.url)}
            if(account!=null&&movie!=null){
                infoBusy=true
                cardInfoWorker.execute{
                    val data=try{XtreamClient.movieInfo(account,movie)}catch(_:Exception){null}
                    ui.post{if(!isDestroyed){infoBusy=false;if(generation==cardGeneration){if(data!=null)infoCache.put(movie.url,data)else infoFailures.put(movie.url,SystemClock.elapsedRealtime());repaintCards()};scheduleCardWork()}}
                }
            }
        }
    }
    private fun cardInfo(ch:Channel){
        val data=cardData(ch)
        val message=listOf(ch.name,data.meta,data.description.ifBlank{"Keine weitere Beschreibung verfügbar"}).filter{it.isNotBlank()}.joinToString("\n\n")
        TvDialogBuilder().setTitle(if(ch.kind==MediaKind.MOVIE)"Filminfo" else if(ch.seriesId.isNotBlank())"Serieninfo" else "Folgeninfo").setMessage(message)
            .setPositiveButton("OK",null).setNeutralButton(if(ch.url in favorites)"Favorit entfernen" else "Als Favorit"){_,_->favorite(ch)}.show()
    }
    private fun updateSectionButtons() {
        guideButton.visibility=if(section==MediaKind.LIVE)View.VISIBLE else View.GONE
        val counts=all.groupingBy { it.kind }.eachCount()
        sectionButtons.forEach { (kind,b) -> val chosen=kind==section;b.isActivated=chosen;b.setTypeface(null,if(chosen)Typeface.BOLD else Typeface.NORMAL);b.text=(if(chosen) "● " else "")+kind.label+" (${counts[kind] ?: 0})" }
    }
    private fun selectSection(kind: MediaKind) {
        if(episodeSeries!=null){stopForBrowse();episodeSeries=null;episodes=emptyList()}
        if(kind!=MediaKind.LIVE||current?.kind!=MediaKind.LIVE)stopForBrowse()
        section=kind;applyBrowseLayout();if(kind==MediaKind.LIVE&&current==null)title.text="Kein Sender ausgewählt"; sectionItems=CatalogTools.prioritize(GroupSettings.visible(all.filter{it.kind==kind},hiddenGroups(kind)),preferredGroup); groupIndex=0; search="";activeSearch=false
        groupNames=catalogGroups(kind)
        refreshGroupLabels();groups.setSelection(0); updateSectionButtons(); showGroup()
        if(sectionItems.isEmpty()) status.text="Keine Einträge in ${kind.label}."
        else if(!loading && current==null)status.text="${sectionItems.size} Einträge · Auswahl mit OK"
    }
    private fun catalogGroups(kind:MediaKind):List<String>{
        val base=listOf("Alle ${if(kind==MediaKind.LIVE)"Sender" else kind.label}","★ Favoriten")
        return base+(if(kind==MediaKind.LIVE)listOf(recentGroup)else listOf(continueGroup,recentGroup))+GroupSettings.order(CatalogTools.groups(sectionItems,preferredGroup),pinnedGroups(kind),hiddenGroups(kind))
    }
    private fun refreshGroupLabels(){val selected=if(activeSearch)-1 else groupIndex;groupAdapter.set(CatalogTools.groupDisplayNames(groupNames).mapIndexed{i,name->if(i==selected)"● $name" else name},selected)}
    private fun focusResults(){if(shown.isNotEmpty()){channels.requestFocus();channels.post{channels.setSelection(0)}}else sectionButtons[section]?.requestFocus()}
    private fun initLists(list: List<Channel>) {
        all=list;cardGeneration++;infoCache.evictAll();infoFailures.evictAll();artCache.evictAll();artFailures.evictAll(); val chosen=if(list.any{it.kind==section}) section else list.firstOrNull()?.kind ?: MediaKind.LIVE
        selectSection(chosen); if(all.isNotEmpty()) { groups.requestFocus(); groups.setSelection(0); status.text="${all.size} Einträge geladen · Bereiche oben wählen" }
        else status.text="Keine Playlist gespeichert. Bitte Einrichtung öffnen."
    }
    private fun showGroup() {
        val series=episodeSeries
        if(series!=null){
            shown=if(groupIndex==0)episodes else episodes.filter{it.group==groupNames.getOrNull(groupIndex)}
            episodePosition=0
            refreshRows()
            listHeading.text="Serien › ${series.name} › ${groupNames.getOrNull(groupIndex).orEmpty()} · ${shown.size} Folgen"
            return
        }
        val base=when{
            groupIndex==0->sectionItems
            groupIndex==1->sectionItems.filter{it.url in favorites}
            groupNames.getOrNull(groupIndex)==continueGroup->history.ranked(sectionItems,true)
            groupNames.getOrNull(groupIndex)==recentGroup->history.ranked(sectionItems,false)
            else->sectionItems.filter{it.group==groupNames.getOrNull(groupIndex)}
        }
        shown=if(activeSearch)CatalogTools.search(sectionItems,search)else base
        refreshRows()
        listHeading.text=CatalogTools.navigationLabel(section,groupNames.getOrNull(groupIndex).orEmpty(),search.takeIf{activeSearch},shown.size)
        if(activeSearch)status.text=if(shown.isEmpty())"Keine Treffer für „$search“ in ${section.label}." else "${shown.size} Treffer für „$search“ in ${section.label}."
    }
    private fun favorite(ch:Channel) { if(!favorites.add(ch.url))favorites.remove(ch.url); prefs.edit().putStringSet("favorites",favorites.toSet()).apply(); val pos=channels.selectedItemPosition; showGroup(); if(shown.isNotEmpty())channels.setSelection(pos.coerceIn(0,shown.lastIndex)); Toast.makeText(this,if(ch.url in favorites)"Zu Favoriten hinzugefügt" else "Favorit entfernt",Toast.LENGTH_SHORT).show() }
    private fun searchDialog(){
        val layout=box().apply{setPadding(dp(20),dp(8),dp(20),dp(8))}
        layout.addView(text("Suchbereich",14f,muted))
        val scopes=RadioGroup(this).apply{orientation=RadioGroup.HORIZONTAL}
        val ids=mutableMapOf<Int,MediaKind>()
        MediaKind.values().forEach{kind->val radio=RadioButton(this).apply{id=View.generateViewId();text=kind.label;isFocusable=true};ids[radio.id]=kind;scopes.addView(radio);if(kind==section)scopes.check(radio.id)}
        layout.addView(scopes)
        val q=EditText(this).apply{hint="Titel oder Sendername";setSingleLine(true);inputType=InputType.TYPE_CLASS_TEXT;imeOptions=EditorInfo.IME_ACTION_SEARCH;setText(search);selectAll()}
        layout.addView(q)
        val dialog=TvDialogBuilder().setTitle("Sender, Filme und Serien suchen").setView(layout).setPositiveButton("Suchen",null).setNeutralButton("Suche löschen",null).setNegativeButton("Abbrechen",null).create()
        fun submit(clear:Boolean=false){val kind=ids[scopes.checkedRadioButtonId]?:section;val query=if(clear)"" else q.text.toString().trim();(getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(q.windowToken,0);dialog.dismiss();selectSection(kind);search=query;activeSearch=query.isNotBlank();refreshGroupLabels();showGroup();focusResults()}
        q.setOnEditorActionListener{_,action,event->if(action==EditorInfo.IME_ACTION_SEARCH||action==EditorInfo.IME_ACTION_DONE||(event?.keyCode==KeyEvent.KEYCODE_ENTER&&event.action==KeyEvent.ACTION_UP)){submit();true}else false}
        dialog.setOnShowListener{dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener{submit()};dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener{submit(true)};q.requestFocus();dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);q.post{(getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showSoftInput(q,InputMethodManager.SHOW_IMPLICIT)}}
        dialog.showTv()
    }
    private fun groupPriorityDialog(){
        val labels=arrayOf("Deutschland (DE) zuerst","Österreich (AT) zuerst","Schweiz (CH) zuerst","Alphabetisch – keine Priorität","Eigene Länderkennung eingeben")
        val codes=listOf("DE","AT","CH","")
        fun apply(code:String){preferredGroup=code.trim().uppercase().take(24);prefs.edit().putString("preferredGroup",preferredGroup).apply();selectSection(section);groups.requestFocus();Toast.makeText(this,if(preferredGroup.isEmpty())"Gruppen alphabetisch" else "$preferredGroup zuerst",Toast.LENGTH_SHORT).show()}
        TvDialogBuilder().setTitle("Gruppenreihenfolge").setSingleChoiceItems(labels,codes.indexOf(preferredGroup).takeIf{it>=0}?:4){d,which->d.dismiss();if(which<codes.size)apply(codes[which])else{val edit=EditText(this).apply{hint="z. B. FR oder UK";setSingleLine(true);setText(preferredGroup)};TvDialogBuilder().setTitle("Länderkennung").setView(edit).setPositiveButton("Speichern"){_,_->apply(edit.text.toString())}.setNegativeButton("Abbrechen",null).show()}}.setNegativeButton("Abbrechen",null).show()
    }
    private fun groupActions(group:String){
        val pinned=pinnedGroups();val kind=section
        TvDialogBuilder().setTitle(group).setItems(arrayOf("Ganz nach oben verschieben",if(group in pinned)"Fixierung aufheben" else "Hinter fixierten Gruppen einsortieren","Gruppe ausblenden")){_,i->
            when(i){
                0->prefs.edit().putString("pinned_"+kind.name,com.google.gson.Gson().toJson(listOf(group)+pinned.filterNot{it==group})).apply()
                1->{val order=pinned.filterNot{it==group}+(if(group in pinned)emptyList()else listOf(group));prefs.edit().putString("pinned_"+kind.name,com.google.gson.Gson().toJson(order)).apply()}
                2->prefs.edit().putStringSet("hidden_"+kind.name,hiddenGroups(kind)+group).apply()
            }
            selectSection(kind);groups.requestFocus()
        }.setNegativeButton("Abbrechen",null).show()
    }
    private fun hiddenGroupsDialog(){
        val kind=section
        val hidden=hiddenGroups(kind).sorted()
        if(hidden.isEmpty()){TvDialogBuilder().setTitle("Ausgeblendete Gruppen · "+kind.label).setMessage("Keine ausgeblendeten Gruppen. OK auf einer Gruppe halten, um sie auszublenden oder nach oben zu setzen.").setPositiveButton("OK",null).show();return}
        TvDialogBuilder().setTitle("Wieder einblenden · "+kind.label).setItems(hidden.toTypedArray()){_,i->prefs.edit().putStringSet("hidden_"+kind.name,hidden.toSet()-hidden[i]).apply();selectSection(kind);hiddenGroupsDialog()}.setNeutralButton("Alle einblenden"){_,_->prefs.edit().remove("hidden_"+kind.name).apply();selectSection(kind)}.setNegativeButton("Schließen",null).show()
    }
    private fun profilesDialog(){
        if(loading){Toast.makeText(this,"Bitte laufenden Import abwarten",Toast.LENGTH_SHORT).show();return}
        val ids=listOf("default")+profileIndex.getStringSet("ids",emptySet()).orEmpty().filter{it.matches(Regex("[a-z0-9-]{1,48}"))&&it!="default"}.sortedBy{profileName(it)}
        fun switch(id:String){
            if(id==profileId)return
            if(loading){Toast.makeText(this,"Bitte laufenden Import abwarten",Toast.LENGTH_SHORT).show();return}
            stopForBrowse();server?.close();profileIndex.edit().putString("active",id).apply();recreate()
        }
        TvDialogBuilder().setTitle("IPTV-Profile · "+profileName(profileId)).setItems((ids.map{(if(it==profileId)"● " else "")+profileName(it)}+"+ Neues Profil").toTypedArray()){_,i->
            if(i<ids.size)switch(ids[i])else{
                if(ids.size>=8){Toast.makeText(this,"Maximal 8 Profile",Toast.LENGTH_SHORT).show();return@setItems}
                val edit=EditText(this).apply{hint="Profilname";setSingleLine(true)}
                TvDialogBuilder().setTitle("Neues IPTV-Profil").setView(edit).setPositiveButton("Erstellen"){_,_->val name=edit.text.toString().trim().take(40).ifBlank{"IPTV "+ids.size};val id=java.util.UUID.randomUUID().toString();profileIndex.edit().putStringSet("ids",(ids-"default").toSet()+id).putString("name_"+id,name).apply();switch(id)}.setNegativeButton("Abbrechen",null).show()
            }
        }.setNegativeButton("Schließen",null).show()
    }
    private fun autoRefreshDialog(){
        val values=listOf(0,12,24,48)
        TvDialogBuilder().setTitle("Automatische Aktualisierung beim App-Start").setSingleChoiceItems(arrayOf("Aus","Alle 12 Stunden","Alle 24 Stunden","Alle 48 Stunden"),values.indexOf(autoRefreshHours)){d,i->autoRefreshHours=values[i];prefs.edit().putInt("autoRefreshHours",autoRefreshHours).apply();d.dismiss()}.setNegativeButton("Abbrechen",null).show()
    }
    private fun bufferDialog(){val values=listOf(900,1500,2500,4000);TvDialogBuilder().setTitle("Netzwerkpuffer (beim nächsten Start)").setSingleChoiceItems(arrayOf("900 ms – schneller Wechsel","1500 ms – ausgewogen","2500 ms – stabiler","4000 ms – bei Aussetzern"),values.indexOf(cacheMs)){d,i->cacheMs=values[i];prefs.edit().putInt("cacheMs",cacheMs).apply();d.dismiss();Toast.makeText(this,"Puffer gilt ab dem nächsten Stream",Toast.LENGTH_SHORT).show()}.setNegativeButton("Abbrechen",null).show()}
    private fun audioKey(ch:Channel):String="audioDelay_"+MessageDigest.getInstance("SHA-256").digest(ch.url.toByteArray()).joinToString(""){"%02x".format(it)}
    private fun applyAudioDelay(value:Int, save:Boolean=true):Boolean {
        val ch=current?:return false; val ms=CatalogTools.delayMs(value);audioDelayMs=ms
        if(save)prefs.edit().putInt(audioKey(ch),ms).apply()
        return try{player?.setAudioDelay(CatalogTools.delayUs(ms))==true}catch(_:Exception){false}
    }
    private fun audioSyncDialog(){
        if(current==null){Toast.makeText(this,"Zuerst einen Sender oder Titel starten",Toast.LENGTH_SHORT).show();return}
        val layout=box().apply{setPadding(dp(20),dp(10),dp(20),dp(10))}
        val value=text("",20f,mint);val hint=text("",14f,muted);layout.addView(value);layout.addView(hint)
        fun update(ms:Int){val applied=applyAudioDelay(ms);value.text="Tonversatz: ${if(audioDelayMs>0) "+" else ""}$audioDelayMs ms";hint.text=if(!applied)"Gespeichert; wird beim Start der Wiedergabe erneut angewendet." else "Minus = Ton früher · Plus = Ton später. Einstellung gilt für diesen Stream."}
        val row=box(true);layout.addView(row);row.addView(button("−100 ms"){update(audioDelayMs-100)},LinearLayout.LayoutParams(0,dp(48),1f));row.addView(button("0 ms"){update(0)},LinearLayout.LayoutParams(0,dp(48),1f));row.addView(button("+100 ms"){update(audioDelayMs+100)},LinearLayout.LayoutParams(0,dp(48),1f));update(audioDelayMs)
        TvDialogBuilder().setTitle("Ton-Synchronisation").setView(layout).setPositiveButton("Fertig",null).show()
    }
    private fun playerMenu(){
        if(current==null){Toast.makeText(this,"Zuerst einen Sender oder Titel starten",Toast.LENGTH_SHORT).show();return}
        TvDialogBuilder().setTitle("Wiedergabe").setItems(arrayOf("Tonspur auswählen","Untertitel auswählen","Bildformat","Ton-Synchronisation")){_,i->when(i){0->trackDialog(false);1->trackDialog(true);2->aspectDialog();3->audioSyncDialog()}}.setNegativeButton("Schließen",null).show()
    }
    private fun trackDialog(subtitles:Boolean){
        val p=player?:return
        try{
            val tracks=(if(subtitles)p.spuTracks else p.audioTracks).orEmpty().filter{it.id>=0}
            val ids=(if(subtitles)listOf(-1)else emptyList())+tracks.map{it.id}
            val names=(if(subtitles)listOf("Aus")else emptyList())+tracks.map{it.name?.takeIf{n->n.isNotBlank()}?:"Spur ${it.id}"}
            if(tracks.isEmpty()){TvDialogBuilder().setTitle(if(subtitles)"Untertitel" else "Tonspuren").setMessage("Der Stream stellt aktuell keine auswählbaren Spuren bereit.").setPositiveButton("OK",null).show();return}
            val selected=if(subtitles)p.spuTrack else p.audioTrack
            TvDialogBuilder().setTitle(if(subtitles)"Untertitel" else "Tonspur").setSingleChoiceItems(names.toTypedArray(),ids.indexOf(selected)){d,i->
                try{val ok=if(subtitles)p.setSpuTrack(ids[i])else p.setAudioTrack(ids[i]);if(!ok)Toast.makeText(this,"Spur nicht verfügbar",Toast.LENGTH_SHORT).show()}catch(_:Exception){Toast.makeText(this,"Spur nicht verfügbar",Toast.LENGTH_SHORT).show()};d.dismiss()
            }.setNegativeButton("Abbrechen",null).show()
        }catch(_:Exception){Toast.makeText(this,"Spuren noch nicht verfügbar",Toast.LENGTH_SHORT).show()}
    }
    private fun applyAspect(){
        val p=player?:return
        try{p.scale=0f;p.aspectRatio=listOf<String?>(null,"16:9","4:3","21:9")[aspectChoice]}catch(_:Exception){}
    }
    private fun aspectDialog(){
        TvDialogBuilder().setTitle("Bildformat").setSingleChoiceItems(arrayOf("Original / automatisch","16:9","4:3","21:9"),aspectChoice){d,i->aspectChoice=i;prefs.edit().putInt("aspectChoice",i).apply();applyAspect();d.dismiss()}.setNegativeButton("Abbrechen",null).show()
    }
    private fun seriesOptionsDialog(){
        val options=arrayOf("Nächste Folge automatisch: "+(if(autoplayNext)"Ein" else "Aus"),"Countdown: $nextCountdownSeconds Sekunden","Intro ohne Zeitmarke: "+(if(introSkipSeconds==0)"Kein Sprung" else "$introSkipSeconds Sekunden"))
        TvDialogBuilder().setTitle("Serien-Wiedergabe").setItems(options){_,which->
            when(which){
                0->{autoplayNext=!autoplayNext;prefs.edit().putBoolean("autoplayNext",autoplayNext).apply();seriesOptionsDialog()}
                1->{val values=EpisodePlayback.countdownChoices;TvDialogBuilder().setTitle("Countdown bis nächste Folge").setSingleChoiceItems(values.map{"$it Sekunden"}.toTypedArray(),values.indexOf(nextCountdownSeconds)){d,i->nextCountdownSeconds=values[i];prefs.edit().putInt("nextCountdownSeconds",nextCountdownSeconds).apply();d.dismiss();seriesOptionsDialog()}.setNegativeButton("Zurück"){_,_->seriesOptionsDialog()}.show()}
                2->{val values=EpisodePlayback.skipChoices;TvDialogBuilder().setTitle("Intro-Sprung ohne Zeitmarke").setSingleChoiceItems(values.map{if(it==0)"Nur mit Anbieter-Zeitmarke" else "$it Sekunden"}.toTypedArray(),values.indexOf(introSkipSeconds)){d,i->introSkipSeconds=values[i];prefs.edit().putInt("introSkipSeconds",introSkipSeconds).apply();d.dismiss();seriesOptionsDialog()}.setNegativeButton("Zurück"){_,_->seriesOptionsDialog()}.show()}
            }
        }.setNegativeButton("Schließen",null).show()
    }
    private fun setupDialog(){ TvDialogBuilder().setTitle("IPTV einrichten").setItems(arrayOf("Handy / PC im Heimnetz (QR-Code)","M3U-Link per Fernbedienung","Xtream Codes (direkte API)","Letzter Importstatus","Gespeicherten Link als Xtream-API laden","Gruppenreihenfolge · ${preferredGroup.ifBlank{"Alphabetisch"}}","Netzwerkpuffer · $cacheMs ms","Ton-Synchronisation","Gespeicherte Zugangsdaten anzeigen","EPG-Adresse (XMLTV)","Serien-Wiedergabe","Wiedergabeverlauf löschen","Ausgeblendete Gruppen anzeigen","Playlist automatisch aktualisieren","IPTV-Profile · "+profileName(profileId))){_,which->when(which){0->webSetup();1->manual(false);2->manual(true);3->TvDialogBuilder().setTitle("Importstatus").setMessage(lastImport).setPositiveButton("OK",null).show();4->{val url=prefs.getString("source",null);if(url!=null&&XtreamAccount.fromLink(url)!=null)importSource(url,true)else manual(true)};5->groupPriorityDialog();6->bufferDialog();7->audioSyncDialog();8->savedCredentialsDialog();9->epgSetupDialog();10->seriesOptionsDialog();11->TvDialogBuilder().setTitle("Verlauf löschen?").setMessage("Entfernt gespeicherte Positionen und Gesehen-Markierungen. Favoriten bleiben erhalten.").setPositiveButton("Löschen"){_,_->history.clear();prefs.edit().remove("watchHistory").apply();showGroup()}.setNegativeButton("Abbrechen",null).show();12->hiddenGroupsDialog();13->autoRefreshDialog();14->profilesDialog()}}.setNegativeButton("Schließen",null).show() }
    private fun savedCredentialsDialog(){
        val source=prefs.getString("source",null)
        if(source.isNullOrBlank()){
            TvDialogBuilder().setTitle("Gespeicherte Zugangsdaten").setMessage("Noch keine IPTV-Quelle gespeichert.").setPositiveButton("OK",null).show();return
        }
        val account=XtreamAccount.fromLink(source)
        val content=box().apply{setPadding(dp(20),dp(8),dp(20),dp(12))}
        content.addView(text("Import: "+if(preferredApi(source))"Xtream-API" else "M3U",16f,mint))
        fun field(label:String,value:String):TextView{
            content.addView(text(label,13f,muted));return text(value,16f).apply{setPadding(0,dp(4),0,dp(10));content.addView(this)}
        }
        if(account!=null){field("Server",account.base);field("Benutzername",account.user)}
        val password=account?.let{field("Passwort","••••••••")}
        val link=field("Gespeicherter Link","Aus Sicherheitsgründen ausgeblendet")
        var revealed=false
        lateinit var toggle:Button
        toggle=button("Passwort / Link anzeigen"){
            revealed=!revealed
            password?.text=if(revealed)account?.password.orEmpty() else "••••••••"
            link.text=if(revealed)source else "Aus Sicherheitsgründen ausgeblendet"
            toggle.text=if(revealed)"Passwort / Link verbergen" else "Passwort / Link anzeigen"
        }
        content.addView(toggle,LinearLayout.LayoutParams(-1,dp(46)))
        val scroll=ScrollView(this).apply{isFillViewport=false;addView(content)}
        val dialog=TvDialogBuilder().setTitle("Gespeicherte Zugangsdaten").setView(scroll).setPositiveButton("Schließen",null).create()
        dialog.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        dialog.setOnDismissListener{password?.text="";link.text=""}
        dialog.showTv()
    }
    private fun manual(xtream:Boolean){ val layout=box().apply{setPadding(dp(20),0,dp(20),0)}; fun field(h:String,secret:Boolean=false)=EditText(this).apply{hint=h;setSingleLine(true);inputType=if(secret)InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD else InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI;layout.addView(this)}
        val a=field(if(xtream)"Server-Adresse (https://…)" else "M3U-Link (https://…)"); val u=if(xtream)field("Benutzername") else null; val p=if(xtream)field("Passwort",true) else null; val d=TvDialogBuilder().setTitle(if(xtream)"Xtream Codes" else "M3U-Link").setView(layout).setPositiveButton("Übernehmen",null).setNegativeButton("Abbrechen",null).create(); d.setOnShowListener{d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener{try{val url=if(xtream)Playlist.xtream(a.text.toString(),u!!.text.toString(),p!!.text.toString()) else Playlist.httpUrl(a.text.toString());d.dismiss();importSource(url,xtream)}catch(_:Exception){a.error="Bitte Eingaben prüfen"}}}; d.showTv() }
    private fun webSetup(){ server?.close(); var dialog:AlertDialog?=null; try { val s=SetupServer{form->try{if(loading)throw IllegalStateException("Import läuft bereits");val url=if(form["kind"]=="xtream")Playlist.xtream(form["server"].orEmpty(),form["user"].orEmpty(),form["pass"].orEmpty()) else Playlist.httpUrl(form["url"].orEmpty());ui.post{if(!isDestroyed){dialog?.dismiss();importSource(url,form["kind"]=="xtream")}};true}catch(_:Exception){false}}; server=s; val layout=box().apply{setPadding(dp(24),dp(10),dp(24),dp(10));gravity=Gravity.CENTER_HORIZONTAL}; val qr=QRCodeWriter().encode(s.address,BarcodeFormat.QR_CODE,240,240); val bmp=Bitmap.createBitmap(qr.width,qr.height,Bitmap.Config.ARGB_8888); for(y in 0 until qr.height)for(x in 0 until qr.width)bmp.setPixel(x,y,if(qr[x,y])Color.BLACK else Color.WHITE); layout.addView(ImageView(this).apply{setImageBitmap(bmp)},LinearLayout.LayoutParams(dp(160),dp(160))); layout.addView(text(s.address,14f,mint).apply{gravity=Gravity.CENTER;setTextIsSelectable(true)}); layout.addView(text("QR-Code scannen · Beide Geräte im selben Heimnetz.\nHTTP ist nicht verschlüsselt. Freigabe endet nach 10 Minuten.",13f,muted).apply{gravity=Gravity.CENTER}); dialog=TvDialogBuilder().setTitle("Einrichtung mit Handy / PC").setView(layout).setNegativeButton("Schließen",null).create(); dialog.setOnDismissListener{s.close();if(server===s)server=null};dialog.showTv() } catch(_:Exception){server?.close();server=null;Toast.makeText(this,"Lokale Einrichtung konnte nicht gestartet werden",Toast.LENGTH_LONG).show()} }
    private fun refresh() {
        val url=prefs.getString("source",null)
        if(url==null) setupDialog() else importSource(url,preferredApi(url))
    }
    private fun loadCached() {
        val hasCache=File(profileFiles,"playlist.m3u").isFile
        loading=true
        if(hasCache)showImportStage("Gespeicherte Senderliste wird geladen…")
        worker.execute {
            val parsed=try { PlaylistLoader.read(File(profileFiles,"playlist.m3u"),prefs.getString("cacheSource",prefs.getString("source",null))) } catch(_:Exception){null};val list=parsed?.channels.orEmpty()
            ui.post { if(!isDestroyed) {
                loading=false;epgHeaderUrl=parsed?.epgUrl; initLists(list)
                if(list.isNotEmpty()){
                    finishImportNotice("Senderliste bereit · ${list.size} Einträge",true)
                    val now=System.currentTimeMillis();val last=prefs.getLong("lastRefreshAt",0L)
                    if(last==0L)prefs.edit().putLong("lastRefreshAt",now).apply()
                    else if(autoRefreshHours>0&&now-last>=autoRefreshHours*3600000L){
                        prefs.getString("source",null)?.let{url->
                            val previous=prefs.getString("lastImportedSource",prefs.getString("cacheSource",null))
                            if(url==previous&&preferredApi(url)==prefs.getBoolean("cacheApi",false))importSource(url,preferredApi(url),automatic=true)
                        }
                    }
                }
                else {val source=prefs.getString("source",null);if(source!=null)importSource(source,preferredApi(source))else if(hasCache)finishImportNotice("Keine gespeicherten Einträge gefunden",false)}
            }}
        }
    }
    private fun preferredApi(url:String):Boolean = prefs.getBoolean("sourceApi",false) || (lastImport.contains("HTTP 884") && XtreamAccount.fromLink(url)!=null)
    private fun importSource(url:String, api:Boolean=false,automatic:Boolean=false) {
        if(loading) { Toast.makeText(this,"Import läuft bereits",Toast.LENGTH_SHORT).show(); return }
        // Remember the address independently from import success; keep the last valid cache until replacement succeeds.
        prefs.edit().putString("source",url).putBoolean("sourceApi",api).apply()
        loading=true; status.text="Playlist wird geladen…"; lastImport="Playlist wird geladen…";showImportStage("Senderliste wird geladen · Verbindung zum Anbieter…")
        worker.execute {
            val temp=File(profileFiles,"playlist.tmp")
            try {
                val result=if(api){
                    val account=XtreamAccount.fromLink(url) ?: throw PlaylistFailure("Keine gültige Xtream-Adresse. Server, Benutzername und Passwort eingeben.")
                    XtreamClient.catalog(account){stage->ui.post{if(!isDestroyed&&loading)showImportStage(stage)}}.also{ui.post{if(!isDestroyed&&loading)showImportStage("Einträge werden gespeichert…")};XtreamClient.writeCache(temp,it.channels)}
                }else PlaylistLoader.fetch(url,temp,onParsing={ui.post{if(!isDestroyed&&loading)showImportStage("Senderliste wird ausgewertet…")}}){ bytes -> ui.post { if(!isDestroyed && loading)showImportStage("Senderliste wird geladen · ${bytes/1024} KB empfangen") } }
                if(!temp.renameTo(File(profileFiles,"playlist.m3u")))throw PlaylistFailure("Playlist konnte nicht gespeichert werden.")
                val counts=result.channels.groupingBy{it.kind}.eachCount()
                val message="${if(api)"Xtream-API" else "M3U"}: Import erfolgreich: ${counts[MediaKind.LIVE]?:0} Live-TV, ${counts[MediaKind.MOVIE]?:0} Filme, ${counts[MediaKind.SERIES]?:0} Serien-Einträge."+(if(result.rejected>0)" ${result.rejected} ungültige Zeilen übersprungen." else "")
                prefs.edit().putString("cacheSource",result.base ?: url).putString("lastImport",message).putBoolean("cacheApi",api).putString("lastImportedSource",url).putLong("lastRefreshAt",System.currentTimeMillis()).apply()
                ui.post { if(!isDestroyed){loading=false; lastImport=message;epgHeaderUrl=result.epgUrl;epgCache.clear()
                    if(automatic&&(current!=null||episodeSeries!=null||activeSearch||full)){
                        finishImportNotice("Liste aktualisiert · neue Einträge ab nächstem App-Start",true)
                    }else{initLists(result.channels);status.text=message;finishImportNotice("Senderliste aktualisiert · ${result.channels.size} Einträge",true)}
                    if(!automatic)Toast.makeText(this,"Playlist übernommen: ${result.channels.size} Einträge",Toast.LENGTH_LONG).show()} }
            } catch(e:Exception) {
                temp.delete(); val message=PlaylistLoader.explain(e); prefs.edit().putString("lastImport",message).apply()
                ui.post { if(!isDestroyed){ loading=false;lastImport=message;status.text=message;finishImportNotice("Laden fehlgeschlagen · $message",false); if(active&&!automatic){val dialog=TvDialogBuilder().setTitle("Playlist-Import fehlgeschlagen").setMessage(message+(if(all.isNotEmpty())"\nDie bisherige Liste bleibt erhalten." else "\nDer Link bleibt gespeichert."));if(!api && e is PlaylistFailure && e.httpCode==884 && XtreamAccount.fromLink(url)!=null)dialog.setPositiveButton("Xtream-API verwenden"){_,_->importSource(url,true)}.setNegativeButton("Abbrechen",null)else dialog.setPositiveButton("OK",null);dialog.show()} } }
            }
        }
    }
    private fun epgSetupDialog(){
        val edit=EditText(this).apply{hint="http(s)://…";setSingleLine(true);inputType=InputType.TYPE_TEXT_VARIATION_URI;setText(prefs.getString("epgUrl",""))}
        val dialog=TvDialogBuilder().setTitle("EPG-Adresse (XMLTV)").setMessage("Optional: Die EPG-Adresse Deines Anbieters. Leer = automatisch aus M3U / Xtream.").setView(edit).setPositiveButton("Speichern",null).setNegativeButton("Abbrechen",null).create()
        dialog.setOnShowListener{dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener{try{val value=edit.text.toString().trim();prefs.edit().putString("epgUrl",if(value.isBlank())"" else Playlist.httpUrl(value)).apply();epgCache.clear();dialog.dismiss();current?.takeIf{it.kind==MediaKind.LIVE}?.let{loadEpg(it)}}catch(_:Exception){edit.error="Gültige HTTP(S)-Adresse eingeben"}}}
        dialog.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE);dialog.showTv()
    }
    private fun loadEpg(ch:Channel){
        val token=++epgToken;epgLastRequest=SystemClock.elapsedRealtime();programme=emptyList();epgMessage="EPG wird geladen…";renderEpg()
        val account=prefs.getString("cacheSource",null)?.let{XtreamAccount.fromLink(it)}
        val explicit=prefs.getString("epgUrl","").orEmpty().ifBlank{epgHeaderUrl.orEmpty()}
        val key=ch.url+"|"+explicit
        epgCache[key]?.takeIf{SystemClock.elapsedRealtime()-it.first<300000}?.let{programme=it.second;epgMessage=if(programme.isEmpty())"Keine Programmdaten verfügbar" else "";renderEpg();return}
        epgWorker.execute{
            if(token!=epgToken)return@execute
            var data=emptyList<Programme>();var failed=false
            try{if(account!=null&&explicit.isBlank())data=XtreamClient.epg(account,ch)}catch(_:Exception){failed=true}
            if(data.isEmpty()&&explicit.isNotBlank()&&ch.epgId.isNotBlank()&&token==epgToken){
                try{
                    val file=File(profileCache,"epg.xml");val now=System.currentTimeMillis()
                    if(epgXmlCachedUrl!=explicit||!file.isFile||now-file.lastModified()>30*60000){
                        val temp=File(profileCache,"epg.tmp");try{Epg.download(explicit,temp);if(!temp.renameTo(file))throw IOException("Speichern");epgXmlCachedUrl=explicit}finally{temp.delete()}
                    }
                    data=file.inputStream().buffered().use{Epg.parseXml(it,ch.epgId)}
                }catch(_:Exception){failed=true}
            }
            ui.post{if(!isDestroyed&&token==epgToken&&current?.url==ch.url){
                programme=data;epgMessage=if(data.isNotEmpty())"" else if(failed)"EPG momentan nicht erreichbar" else "Keine Programmdaten verfügbar"
                if(!failed||data.isNotEmpty())epgCache[key]=SystemClock.elapsedRealtime() to data;renderEpg()
            }}
        }
    }
    private fun renderEpg(){
        epgPanel.visibility=if(!full&&!cardsMode()&&current?.kind==MediaKind.LIVE)View.VISIBLE else View.GONE
        if(epgPanel.visibility!=View.VISIBLE)return
        val now=System.currentTimeMillis();val running=Epg.current(programme,now);val next=Epg.next(programme,now)
        epgText.text=if(programme.isEmpty())epgMessage else (running?.let{"Jetzt ${Epg.range(it)} · ${it.title}"}?:"Jetzt: keine Daten")+(next?.let{"\nDanach ${Epg.time(it.start)} · ${it.title}"}?:"")
        epgProgress.visibility=if(running!=null)View.VISIBLE else View.GONE
        if(running!=null)epgProgress.progress=Epg.progress(running,now)
    }
    /** Load a single four-channel page. XMLTV is streamed once for the page. */
    private fun guideDialog(){
        val items=shown.filter{it.kind==MediaKind.LIVE}
        if(items.isEmpty()){Toast.makeText(this,"Keine Sender in dieser Gruppe",Toast.LENGTH_SHORT).show();return}
        val layout=box().apply{setPadding(dp(12),dp(4),dp(12),dp(4))}
        val nav=box(true);layout.addView(nav)
        val heading=text("",15f,mint);layout.addView(heading,LinearLayout.LayoutParams(-1,dp(30)))
        val timeline=box();layout.addView(timeline)
        val pageSize=4
        var start=(channels.selectedItemPosition.coerceAtLeast(0)/pageSize*pageSize).coerceAtMost((items.lastIndex/pageSize)*pageSize)
        val window=2*3600000L;val base=System.currentTimeMillis()/1800000L*1800000L;var offset=0
        var data=emptyMap<String,List<Programme>>();var ready=false
        var open=true
        lateinit var dialog:AlertDialog
        fun render(){
            timeline.removeAllViews()
            val from=base+offset*window;val to=from+window
            heading.text="Sender ${start+1}–${minOf(start+pageSize,items.size)} von ${items.size} · "+Epg.time(from)+"–"+Epg.time(to)
            val axis=box(true);axis.addView(text("Sender",13f,muted),LinearLayout.LayoutParams(dp(145),dp(26)))
            for(i in 0..3)axis.addView(text(Epg.time(from+i*1800000L),13f,muted),LinearLayout.LayoutParams(0,dp(26),1f))
            timeline.addView(axis)
            for(ch in items.drop(start).take(pageSize)){
                val row=box(true)
                val select=button(ch.name){dialog.dismiss();play(ch)}.apply{maxLines=2;ellipsize=android.text.TextUtils.TruncateAt.END;textSize=12f}
                row.addView(select,LinearLayout.LayoutParams(dp(145),dp(65)))
                var cursor=from
                fun blank(until:Long){if(until>cursor){row.addView(text(if(!ready)"Lädt…" else "–",12f,muted).apply{gravity=Gravity.CENTER},LinearLayout.LayoutParams(0,dp(65),(until-cursor).toFloat()));cursor=until}}
                for(pr in data[ch.url].orEmpty().filter{it.end>from&&it.start<to}.sortedBy{it.start}){
                    val begin=maxOf(cursor,pr.start,from);val end=minOf(to,pr.end)
                    if(end<=begin)continue
                    blank(begin)
                    val b=button(pr.title){TvDialogBuilder().setTitle(pr.title).setMessage(Epg.range(pr)+"\n\n"+pr.description.ifBlank{"Keine Beschreibung verfügbar"}).setPositiveButton("OK",null).show()}.apply{maxLines=2;ellipsize=android.text.TextUtils.TruncateAt.END;textSize=12f;setPadding(dp(4),0,dp(4),0)}
                    row.addView(b,LinearLayout.LayoutParams(0,dp(65),(end-begin).toFloat()).apply{leftMargin=dp(1)})
                    cursor=end
                }
                blank(to);timeline.addView(row)
            }
        }
        fun load(){
            ready=false;data=emptyMap();render()
            val token=++guideToken;val page=items.drop(start).take(pageSize)
            val account=prefs.getString("cacheSource",null)?.let{XtreamAccount.fromLink(it)}
            val explicit=prefs.getString("epgUrl","").orEmpty().ifBlank{epgHeaderUrl.orEmpty()}
            val cached=page.mapNotNull{ch->epgCache[ch.url+"|"+explicit]?.takeIf{SystemClock.elapsedRealtime()-it.first<300000}?.let{ch.url to it.second}}.toMap()
            epgWorker.execute{
                if(token!=guideToken)return@execute
                val result=cached.toMutableMap()
                try{
                    if(explicit.isNotBlank()){
                        val file=File(profileCache,"epg.xml");val now=System.currentTimeMillis()
                        if(epgXmlCachedUrl!=explicit||!file.isFile||now-file.lastModified()>30*60000){
                            val temp=File(profileCache,"epg.tmp");try{Epg.download(explicit,temp);if(!temp.renameTo(file))throw IOException("Speichern");epgXmlCachedUrl=explicit}finally{temp.delete()}
                        }
                        val ids=page.map{it.epgId}.filter{it.isNotBlank()}.toSet()
                        if(ids.isNotEmpty()&&token==guideToken){
                            val xml=file.inputStream().buffered().use{Epg.parseXmlPage(it,ids)}
                            for(ch in page)result[ch.url]=xml[ch.epgId].orEmpty()
                        }
                    }else if(account!=null){
                        for(ch in page){if(token!=guideToken)break;if(ch.url !in result)try{result[ch.url]=XtreamClient.epg(account,ch)}catch(_:Exception){}}
                    }
                }catch(_:Exception){}
                ui.post{if(open&&!isDestroyed&&token==guideToken){data=result;ready=true;for((url,pr) in result)epgCache[url+"|"+explicit]=SystemClock.elapsedRealtime() to pr;render()}}
            }
        }
        fun control(label:String,action:()->Unit){nav.addView(button(label,action).apply{textSize=12f;setPadding(dp(4),0,dp(4),0)},LinearLayout.LayoutParams(0,dp(44),1f))}
        control("↑ Sender"){if(start>0){start=(start-pageSize).coerceAtLeast(0);load()}}
        control("↓ Sender"){if(start+pageSize<items.size){start+=pageSize;load()}}
        control("−2 Stunden"){if(offset>0){offset--;render()}}
        control("Jetzt"){offset=0;render()}
        control("+2 Stunden"){if(offset<23){offset++;render()}}
        dialog=TvDialogBuilder().setTitle("TV-Guide · "+groupNames.getOrNull(groupIndex).orEmpty()).setView(layout).setNegativeButton("Schließen",null).create()
        dialog.setOnDismissListener{open=false;guideToken++}
        dialog.showTv();dialog.window?.setLayout((resources.displayMetrics.widthPixels*0.94).toInt(),-2)
        load()
    }
    private fun programmeDialog(){
        if(programme.isEmpty()){TvDialogBuilder().setTitle("TV-Programm").setMessage(epgMessage.ifBlank{"Keine Programmdaten verfügbar"}).setPositiveButton("OK",null).show();return}
        val now=System.currentTimeMillis();val items=programme.filter{it.end>now}.ifEmpty{programme}
        TvDialogBuilder().setTitle("TV-Programm · ${current?.name.orEmpty()}").setItems(items.map{"${Epg.range(it)}  ${it.title}"}.toTypedArray()){_,p->val item=items[p];TvDialogBuilder().setTitle(item.title).setMessage(Epg.range(item)+"\n\n"+item.description.ifBlank{"Keine Beschreibung verfügbar"}).setPositiveButton("OK",null).show()}.setNegativeButton("Zurück",null).show()
    }
    private fun stopForBrowse(){
        sampleHistory(true);ui.removeCallbacks(historyTicker);resumePending=null
        userStop=true;playbackGeneration++;clearSeriesAction();retry?.let{ui.removeCallbacks(it)};retry=null;player?.stop();current=null;epgToken++;renderEpg()
    }
    private fun enterEpisodes(series:Channel,items:List<Channel>){
        returnGroup=groupIndex;returnSearch=search;returnActiveSearch=activeSearch;returnPosition=channels.selectedItemPosition.coerceAtLeast(0)
        stopForBrowse();episodeSeries=series;episodes=items;groupIndex=0;activeSearch=false;search="";episodePosition=0;applyBrowseLayout()
        groupNames=listOf("Alle Folgen")+items.map{it.group}.distinct();refreshGroupLabels();groups.setSelection(0);showGroup();focusResults()
    }
    private fun leaveEpisodes(){
        stopForBrowse();episodeSeries=null;episodes=emptyList();section=MediaKind.SERIES;applyBrowseLayout()
        groupNames=catalogGroups(MediaKind.SERIES)
        groupIndex=returnGroup.coerceIn(0,groupNames.lastIndex);search=returnSearch;activeSearch=returnActiveSearch
        refreshGroupLabels();groups.setSelection(groupIndex);showGroup();channels.requestFocus();if(shown.isNotEmpty())channels.setSelection(returnPosition.coerceIn(0,shown.lastIndex))
        title.text="Serie auswählen";status.text="OK: Folgenübersicht öffnen"
    }
    private fun openSeries(series:Channel,resume:WatchEntry?=null) {
        if(loading){Toast.makeText(this,"Bitte laufenden Import abwarten",Toast.LENGTH_SHORT).show();return}
        val account=prefs.getString("cacheSource",null)?.let{XtreamAccount.fromLink(it)}
        if(account==null||!prefs.getBoolean("cacheApi",false)){Toast.makeText(this,"Serie benötigt einen gültigen Xtream-Zugang",Toast.LENGTH_LONG).show();return}
        loading=true;status.text="Folgen werden geladen…";Toast.makeText(this,"Folgen werden geladen…",Toast.LENGTH_SHORT).show()
        worker.execute{try{val items=XtreamClient.episodes(account,series);ui.post{if(!isDestroyed){loading=false;if(active&&section==MediaKind.SERIES){
            enterEpisodes(series,items)
            if(resume!=null){
                val target=items.firstOrNull{WatchHistory.key(it)==resume.key}
                if(target!=null){episodePosition=shown.indexOf(target).coerceAtLeast(0);startVod(target,true)}
                else Toast.makeText(this,"Gespeicherte Folge ist nicht mehr verfügbar",Toast.LENGTH_LONG).show()
            }
        }}}}catch(e:Exception){ui.post{if(!isDestroyed){loading=false;status.text=PlaylistLoader.explain(e);if(active)TvDialogBuilder().setTitle("Folgen nicht verfügbar").setMessage(PlaylistLoader.explain(e)).setPositiveButton("OK",null).show()}}}}
    }
    private fun startVod(ch:Channel,directResume:Boolean=false){
        val saved=history.entry(ch)?.takeIf{history.canResume(it)}
        fun start(position:Long){detail.visibility=View.VISIBLE;play(ch,resumePosition=position);if(!full)toggleFull()}
        if(saved==null){start(0);return}
        if(directResume){start(saved.position);return}
        TvDialogBuilder().setTitle(ch.name).setItems(arrayOf("Fortsetzen bei "+CatalogTools.playbackTime(saved.position),"Von vorne starten")){_,i->start(if(i==0)saved.position else 0)}.setNegativeButton("Abbrechen",null).show()
    }
    private fun storeHistory(ch:Channel,position:Long,duration:Long,completed:Boolean=false){
        if(history.save(ch,episodeSeries,position,duration,completed)){
            prefs.edit().putString("watchHistory",history.json()).apply();lastHistoryWrite=SystemClock.elapsedRealtime()
        }
    }
    private fun sampleHistory(force:Boolean=false){
        if(!isVod()||userStop)return
        val p=player?:return
        val ch=current?:return
        val now=SystemClock.elapsedRealtime()
        val actual=try{p.time}catch(_:Exception){-1L}
        val duration=try{p.length}catch(_:Exception){-1L}
        val pending=resumePending
        if(pending!=null){
            if(force)return // don't overwrite a saved position before a resume has been attempted
            if(now>=resumeUntil){
                resumePending=null;showPlaybackOverlay("Fortsetzen nicht möglich – Stream nicht spulbar.")
            }else if(p.isPlaying&&p.isSeekable&&duration>0L){
                val target=pending.coerceAtMost((duration-1000L).coerceAtLeast(0L))
                if(target>=5000L&&(try{p.setTime(target,false)>=0}catch(_:Exception){false})){
                    lastVodPosition=target;lastVodDuration=duration;resumePending=null;pendingSeek=target;lastSeekAt=now;showPlaybackOverlay("Fortgesetzt bei "+CatalogTools.playbackTime(target))
                }else{resumePending=null;showPlaybackOverlay("Fortsetzen nicht unterstützt.")}
            }
            return
        }
        if(pendingSeek!=null&&now-lastSeekAt<2500L)return
        if(actual>=0)lastVodPosition=actual
        if(duration>0)lastVodDuration=duration
        if(force||(!vodPaused&&p.isPlaying&&now-lastHistoryWrite>=15000L))storeHistory(ch,lastVodPosition,lastVodDuration)
    }
    private fun ensurePlayer():MediaPlayer{
        player?.let{return it}
        val l=LibVLC(this,arrayListOf("--network-caching=$cacheMs","--no-video-title-show"));lib=l
        val p=MediaPlayer(l);player=p;p.attachViews(video,null,false,false);return p
    }
    private fun play(ch:Channel, reset:Boolean=true,resumePosition:Long=0L){
        if(!active)return
        if(ch.seriesId.isNotBlank()){openSeries(ch);return}
        sampleHistory(true)
        ui.removeCallbacks(historyTicker)
        retry?.let{ui.removeCallbacks(it)};retry=null
        val generation=++playbackGeneration
        clearSeriesAction();introUsed=false;lastSeriesTime=0L;lastSeriesDuration=0L
        current=ch;lastVodPosition=0L;lastVodDuration=0L;lastHistoryWrite=SystemClock.elapsedRealtime()
        resumePending=resumePosition.takeIf{it>=5000};resumeUntil=SystemClock.elapsedRealtime()+25000L
        if(ch.kind==MediaKind.LIVE)loadEpg(ch)else{epgToken++;renderEpg()}
        pendingSeek=null;lastSeekAt=0L;vodPaused=false;hidePlaybackOverlay()
        audioDelayMs=prefs.getInt(audioKey(ch),0);userStop=false;if(reset)attempts=0
        title.text=ch.name;status.text="Verbindung wird aufgebaut…"
        try{
            val p=ensurePlayer();p.stop()
            val m=Media(lib!!,Uri.parse(ch.url));m.setHWDecoderEnabled(true,false);m.addOption(":network-caching=$cacheMs");p.media=m;m.release()
            p.setEventListener{event->
                if(event.type==MediaPlayer.Event.Playing||event.type==MediaPlayer.Event.Paused||event.type==MediaPlayer.Event.Buffering||event.type==MediaPlayer.Event.EncounteredError||event.type==MediaPlayer.Event.EndReached)
                    ui.post{
                        if(!active||player!==p||generation!=playbackGeneration||userStop)return@post
                        when(event.type){
                            MediaPlayer.Event.Playing->{vodPaused=false;applyAudioDelay(audioDelayMs,false);applyAspect();status.text="${current?.kind?.label ?: ""} · Wiedergabe";attempts=0
                                if(ch.kind==MediaKind.LIVE&&lastHistoryWrite!=Long.MAX_VALUE){storeHistory(ch,0,0);lastHistoryWrite=Long.MAX_VALUE}
                            }
                            MediaPlayer.Event.Paused->{vodPaused=true;status.text="Pausiert";sampleHistory(true)}
                            MediaPlayer.Event.Buffering->status.text="Puffert…"
                            MediaPlayer.Event.EncounteredError->scheduleRetry()
                            MediaPlayer.Event.EndReached->if(current?.kind==MediaKind.LIVE)scheduleRetry()else finishVod()
                            else->Unit
                        }
                    }
            }
            p.play()
            if(isVod())ui.post(historyTicker)
            if(full&&isSeriesEpisode())startSeriesTicker()
        }catch(_:Exception){scheduleRetry()}
    }
    private fun isSeriesEpisode()=current?.let{it.kind==MediaKind.SERIES&&it.seriesId.isBlank()}==true
    private fun clearSeriesAction(){
        ui.removeCallbacks(seriesTicker);nextEpisode=null;nextDeadline=null;seriesAction.visibility=View.GONE
    }
    private fun startSeriesTicker(){ui.removeCallbacks(seriesTicker);if(active&&full&&isSeriesEpisode())ui.post(seriesTicker)}
    private fun renderNext(){
        val next=nextEpisode?:return
        // Never start unattended while a dialog or another window owns the focus.
        if(!hasWindowFocus())nextDeadline=null
        val deadline=nextDeadline
        val remaining=deadline?.let{EpisodePlayback.secondsRemaining(it,SystemClock.elapsedRealtime())}
        if(remaining==0L){startNextEpisode();return}
        seriesActionTitle.text=if(remaining!=null)"Nächste Folge in $remaining s" else "Nächste Folge"
        seriesActionText.text=next.name+"\nOK: jetzt starten · Zurück: abbrechen"
        seriesActionProgress.visibility=if(remaining!=null)View.VISIBLE else View.GONE
        seriesActionProgress.progress=if(remaining!=null)(remaining*1000/nextCountdownSeconds).toInt().coerceIn(0,1000)else 0
        seriesAction.visibility=View.VISIBLE
    }
    private fun updateSeriesAction(){
        if(nextEpisode!=null){renderNext();return}
        val p=player?:return
        val ch=current?:return
        if(userStop){seriesAction.visibility=View.GONE;return}
        val position=try{p.time}catch(_:Exception){-1L}
        val length=try{p.length}catch(_:Exception){-1L}
        if(position>=0)lastSeriesTime=position
        if(length>0)lastSeriesDuration=length
        val target=if(!introUsed&&!vodPaused&&p.isPlaying&&p.isSeekable)EpisodePlayback.introTarget(ch,position,length,introSkipSeconds)else null
        if(target==null){seriesAction.visibility=View.GONE;return}
        val marked=EpisodePlayback.usesIntroMark(ch,length)
        seriesActionTitle.text=if(marked)"OK: Intro überspringen" else "OK: Intro +${(target-position)/1000} s"
        seriesActionText.text=if(marked)"Zur Intro-Endmarke springen" else "Manueller Sprung · Zurück: Übersicht"
        seriesActionProgress.visibility=View.GONE;seriesAction.visibility=View.VISIBLE
    }
    private fun skipIntro(){
        val p=player?:return
        val ch=current?:return
        val pos=p.time;val target=EpisodePlayback.introTarget(ch,pos,p.length,introSkipSeconds)?:return
        if(!p.isSeekable||introUsed||userStop)return
        try{
            if(p.setTime(target,false)<0){showPlaybackOverlay("Intro-Sprung wird vom Stream nicht unterstützt.");return}
            introUsed=true;seriesAction.visibility=View.GONE;pendingSeek=target;lastSeekAt=SystemClock.elapsedRealtime();showPlaybackOverlay("Intro übersprungen")
        }catch(_:Exception){showPlaybackOverlay("Intro-Sprung fehlgeschlagen.")}
    }
    private fun finishVod(){
        val ch=current?:return
        ui.removeCallbacks(historyTicker)
        val endPosition=maxOf(lastVodPosition,lastSeriesTime,try{player?.time?:0L}catch(_:Exception){0L})
        val length=maxOf(lastVodDuration,lastSeriesDuration,try{player?.length?:0L}catch(_:Exception){0L})
        val completed=EpisodePlayback.completedNormally(endPosition,length)
        if(resumePending==null)storeHistory(ch,endPosition,length,completed)
        resumePending=null
        status.text="Wiedergabe beendet";userStop=true;pendingSeek=null
        retry?.let{ui.removeCallbacks(it)};retry=null
        val next=if(full&&episodeSeries!=null)EpisodePlayback.next(episodes,ch)else null
        if(next!=null){
            hidePlaybackOverlay();nextEpisode=next

            nextDeadline=if(autoplayNext&&hasWindowFocus()&&EpisodePlayback.completedNormally(endPosition,length))SystemClock.elapsedRealtime()+nextCountdownSeconds*1000L else null
            startSeriesTicker();renderNext()
        }else{ui.removeCallbacks(seriesTicker);seriesAction.visibility=View.GONE;showPlaybackOverlay("Wiedergabe beendet · Zurück zur Übersicht")}
    }
    private fun startNextEpisode(){
        val next=nextEpisode?:return
        if(!active||!full||episodeSeries==null)return
        clearSeriesAction()
        // Preserve "Alle Folgen"; otherwise move to the next season when crossing a boundary.
        if(groupIndex!=0&&groupNames.getOrNull(groupIndex)!=next.group){
            groupIndex=groupNames.indexOf(next.group).coerceAtLeast(0)
            refreshGroupLabels();groups.setSelection(groupIndex);showGroup()
        }
        episodePosition=shown.indexOfFirst{it.url==next.url}.coerceAtLeast(0)
        play(next);showPlaybackOverlay("Nächste Folge: ${next.name}")
    }
    private fun scheduleRetry(){if(retry!=null||!active||userStop)return;val ch=current?:return;if(attempts>=3){status.text="Stream nicht erreichbar. Sender erneut wählen.";userStop=true;return};attempts++;status.text="Verbindung unterbrochen · Versuch $attempts/3";retry=Runnable{retry=null;if(current==ch&&active)play(ch,false,resumePending?:lastVodPosition)};ui.postDelayed(retry!!,attempts*1500L)}
    private fun isVod():Boolean=current?.let{it.kind!=MediaKind.LIVE&&it.seriesId.isBlank()}==true
    private fun hidePlaybackOverlay(){
        overlayHide?.let{ui.removeCallbacks(it)};overlayHide=null
        overlayTick?.let{ui.removeCallbacks(it)};overlayTick=null
        playbackNotice=null;playbackOverlay.visibility=View.GONE
    }
    private fun updatePlaybackOverlay(){
        val p=player?:return
        val now=SystemClock.elapsedRealtime()
        val actual=try{p.time.coerceAtLeast(0L)}catch(_:Exception){0L}
        val duration=try{p.length}catch(_:Exception){-1L}
        val pending=pendingSeek
        if(pending!=null&&(kotlin.math.abs(actual-pending)<=1500L||now-lastSeekAt>=2500L))pendingSeek=null
        val position=pendingSeek?:actual
        playbackTime.text=(if(pendingSeek!=null)"Spule zu " else if(vodPaused)"Pause · " else "")+CatalogTools.playbackTime(position)+" / "+if(duration>0)CatalogTools.playbackTime(duration) else "--:--"
        playbackProgress.visibility=if(duration>0)View.VISIBLE else View.GONE
        if(duration>0)playbackProgress.progress=CatalogTools.playbackProgress(position,duration)
        playbackHint.text=playbackNotice?:"← / → 10 s spulen · Gedrückt halten: schneller · ↓ Pause / Weiter · ↑ Player-Menü · Zurück: Übersicht"
    }
    private fun showPlaybackOverlay(notice:String?=null){
        if(!full||!isVod()||!active)return
        playbackNotice=notice;playbackOverlay.visibility=View.VISIBLE;updatePlaybackOverlay()
        overlayHide?.let{ui.removeCallbacks(it)}
        overlayHide=Runnable{hidePlaybackOverlay()};ui.postDelayed(overlayHide!!,5500L)
        if(overlayTick==null){
            overlayTick=object:Runnable{override fun run(){if(full&&isVod()&&playbackOverlay.visibility==View.VISIBLE){updatePlaybackOverlay();ui.postDelayed(this,500L)}else overlayTick=null}}
            ui.postDelayed(overlayTick!!,500L)
        }
    }
    private fun seekVod(direction:Int,repeat:Int=0){
        val p=player?:return
        if(!isVod()||userStop)return
        val now=SystemClock.elapsedRealtime()
        if(repeat>0&&now-lastSeekAt<200L)return
        if(!p.isSeekable){showPlaybackOverlay("Spulen noch nicht verfügbar oder vom Anbieter nicht unterstützt.");return}
        val currentTime=p.time
        if(currentTime<0){showPlaybackOverlay("Warte, bis die Wiedergabe gestartet ist.");return}
        val base=pendingSeek?.takeIf{now-lastSeekAt<2500L}?:currentTime
        val target=CatalogTools.seekTarget(base,direction,repeat,p.length)
        try{
            val result=p.setTime(target,false)
            if(result<0){pendingSeek=null;showPlaybackOverlay("Der Stream erlaubt dieses Spulen nicht.");return}
            pendingSeek=target;lastSeekAt=now;showPlaybackOverlay()
        }catch(_:Exception){pendingSeek=null;showPlaybackOverlay("Spulen fehlgeschlagen.")}
    }
    private fun pauseVod(){
        val p=player?:return
        if(!isVod()||userStop)return
        try{
            when{vodPaused->{p.play();vodPaused=false};p.isPlaying->{p.pause();vodPaused=true};else->{showPlaybackOverlay("Warte, bis die Wiedergabe gestartet ist.");return}}
            showPlaybackOverlay()
        }catch(_:Exception){showPlaybackOverlay("Pause/Fortsetzen nicht verfügbar.")}
    }
    private fun toggleFull(){
        val resumePosition=episodePosition
        full=!full;importBanner.visibility=if(full||!importNoticeActive)View.GONE else View.VISIBLE
        bar.visibility=if(full)View.GONE else View.VISIBLE;sectionBar.visibility=bar.visibility;listHeading.visibility=bar.visibility;help.visibility=bar.visibility
        for(i in 1 until detail.childCount)detail.getChildAt(i).visibility=if(full)View.GONE else View.VISIBLE
        root.setPadding(if(full)0 else dp(30),if(full)0 else dp(16),if(full)0 else dp(30),if(full)0 else dp(16))
        detail.setPadding(if(full)0 else dp(10),if(full)0 else dp(8),0,0)
        if(!full){
            hidePlaybackOverlay();clearSeriesAction()
            if(cardsMode())stopForBrowse()
            if(!activeSearch&&episodeSeries==null&&groupNames.getOrNull(groupIndex) in listOf(continueGroup,recentGroup))showGroup()
            else if(cardsMode())cardAdapter.notifyDataSetChanged()
            applyBrowseLayout()
            channels.requestFocus()
            if(cardsMode()&&shown.isNotEmpty()){channels.setSelection(resumePosition.coerceIn(0,shown.lastIndex));scheduleCardWork()}
        }else{applyBrowseLayout();if(isVod())showPlaybackOverlay();if(isSeriesEpisode())startSeriesTicker()}
        renderEpg();immersive()
    }
    override fun dispatchKeyEvent(event:KeyEvent):Boolean{
        val key=event.keyCode
        if(event.action==KeyEvent.ACTION_UP&&fullKeys.remove(key))return true
        if(full&&event.action==KeyEvent.ACTION_DOWN){
            if(nextEpisode!=null){
                val handled=when(key){
                    KeyEvent.KEYCODE_DPAD_CENTER,KeyEvent.KEYCODE_ENTER,KeyEvent.KEYCODE_MEDIA_PLAY->{if(event.repeatCount==0)startNextEpisode();true}
                    KeyEvent.KEYCODE_BACK->{if(event.repeatCount==0)toggleFull();true}
                    KeyEvent.KEYCODE_DPAD_LEFT,KeyEvent.KEYCODE_DPAD_RIGHT,KeyEvent.KEYCODE_DPAD_UP,KeyEvent.KEYCODE_DPAD_DOWN,KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE->true
                    else->false
                }
                if(handled){fullKeys.add(key);return true}
            }
            val handled=if(isVod())when(key){
                KeyEvent.KEYCODE_DPAD_LEFT,KeyEvent.KEYCODE_MEDIA_REWIND->{seekVod(-1,event.repeatCount);true}
                KeyEvent.KEYCODE_DPAD_RIGHT,KeyEvent.KEYCODE_MEDIA_FAST_FORWARD->{seekVod(1,event.repeatCount);true}
                KeyEvent.KEYCODE_DPAD_DOWN,KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE->{if(event.repeatCount==0)pauseVod();true}
                KeyEvent.KEYCODE_DPAD_UP,KeyEvent.KEYCODE_MENU->{if(event.repeatCount==0)playerMenu();true}
                KeyEvent.KEYCODE_DPAD_CENTER,KeyEvent.KEYCODE_ENTER->{if(event.repeatCount==0){if(isSeriesEpisode()&&seriesAction.visibility==View.VISIBLE)skipIntro()else toggleFull()};true}
                KeyEvent.KEYCODE_BACK->{if(event.repeatCount==0)toggleFull();true}
                else->false
            }else when(key){
                KeyEvent.KEYCODE_DPAD_RIGHT,KeyEvent.KEYCODE_MENU->{if(event.repeatCount==0)playerMenu();true}
                KeyEvent.KEYCODE_DPAD_CENTER,KeyEvent.KEYCODE_ENTER,KeyEvent.KEYCODE_BACK->{if(event.repeatCount==0)toggleFull();true}
                KeyEvent.KEYCODE_DPAD_UP,KeyEvent.KEYCODE_CHANNEL_UP,KeyEvent.KEYCODE_DPAD_DOWN,KeyEvent.KEYCODE_CHANNEL_DOWN->{val idx=shown.indexOf(current);val delta=if(key==KeyEvent.KEYCODE_DPAD_UP||key==KeyEvent.KEYCODE_CHANNEL_UP)1 else -1;if(current?.kind==MediaKind.LIVE&&shown.isNotEmpty())play(shown[(idx+delta+shown.size)%shown.size]);true}
                else->false
            }
            if(handled){fullKeys.add(key);return true}
        }
        return super.dispatchKeyEvent(event)
    }
    @Deprecated("Deprecated in Android") override fun onBackPressed(){if(full)toggleFull()else if(episodeSeries!=null)leaveEpisodes()else super.onBackPressed()}
    override fun onStart(){super.onStart();active=true;ui.post(epgTicker);current?.let{play(it,resumePosition=if(it.kind==MediaKind.LIVE)0L else history.entry(it)?.takeIf{history.canResume(it)}?.position?:0L)};scheduleCardWork()}
    override fun onStop(){guideToken++;sampleHistory(true);ui.removeCallbacks(historyTicker);active=false;if(nextEpisode!=null&&full)toggleFull();clearSeriesAction();playbackGeneration++;cardWork?.let{ui.removeCallbacks(it)};cardWork=null;ui.removeCallbacks(epgTicker);hidePlaybackOverlay();fullKeys.clear();server?.close();server=null;retry?.let{ui.removeCallbacks(it)};retry=null;userStop=true;player?.stop();super.onStop()}
    override fun onDestroy(){player?.detachViews();player?.release();lib?.release();player=null;lib=null;worker.shutdownNow();epgWorker.shutdownNow();artWorker.shutdownNow();cardInfoWorker.shutdownNow();artCache.evictAll();infoCache.evictAll();ui.removeCallbacksAndMessages(null);super.onDestroy()}
}
