package com.filmenglish.player

import android.app.*
import android.os.*
import android.content.*
import android.net.Uri
import android.media.MediaExtractor
import android.media.MediaFormat
import android.graphics.Color
import android.view.*
import android.widget.*
import androidx.media3.common.*
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.common.util.UnstableApi
import kotlin.concurrent.thread

@UnstableApi
class MainActivity : Activity() {
 data class Cue(val start:Long,val end:Long,val text:String)
 data class Track(val label:String,val cues:List<Cue>)
 lateinit var player:ExoPlayer; lateinit var view:PlayerView; lateinit var root:FrameLayout; lateinit var panel:LinearLayout; lateinit var overlay:ScrollView; var full=false; lateinit var last:TextView; lateinit var status:TextView
 lateinit var captions:Array<TextView>; lateinit var choices:Array<Spinner>; lateinit var audio:Spinner; lateinit var play:Button; lateinit var seek:SeekBar
 var tracks=listOf<Track>(); var selected=intArrayOf(-1,-1); var pos=floatArrayOf(.75f,.9f); var back=5; var forward=10; var loop=false; var loopCue:Cue?=null; var lastCue:Cue?=null; var lastTexts=arrayOf("",""); var generation=0; var dragging=false; var uri:Uri?=null; var audioOptions=listOf<Pair<Tracks.Group,Int>>(); var updatingAudio=false; lateinit var backButton:Button; lateinit var forwardButton:Button; lateinit var quick:LinearLayout; lateinit var more:LinearLayout; var expanded=true; var audioSignature=""; lateinit var topBar:LinearLayout; lateinit var centerBar:LinearLayout; lateinit var clock:TextView; lateinit var fileTitle:TextView; var locked=false; var sizes=floatArrayOf(20f,20f); var offsets=longArrayOf(0,0); var touchingControls=false;var hideArmed=false; val hideTask=Runnable{hideArmed=false;if(canAutoHide()) showControls(false)}
 lateinit var portraitPlay:Button
 lateinit var welcome:LinearLayout
 var gestureY=0f; var gestureX=0f; var gestureMode=0; var gestureBase=0f; var lastSave=0L
 fun filmKey(suffix:String)=uri?.toString()?.let{"$it::$suffix"}
 fun saveFilm(){val u=uri?:return; if(player.playbackState==Player.STATE_IDLE)return; prefs.edit().putLong(u.toString(),player.currentPosition).apply()}
 fun saveCaptionSettings(){prefs.edit().putFloat("size0",sizes[0]).putFloat("size1",sizes[1]).putLong("offset0",offsets[0]).putLong("offset1",offsets[1]).apply()}
 val handler=Handler(Looper.getMainLooper()); val prefs by lazy { getSharedPreferences("settings",0) }
 fun dp(n:Int)=(n*resources.displayMetrics.density).toInt()
 fun text(s:String, size:Float=14f)=TextView(this).apply { text=s; textSize=size; setTextColor(Color.WHITE) }
 fun button(s:String, f:()->Unit)=Button(this).apply { text=s; isAllCaps=false; setTextColor(0xffb8f4dd.toInt()); background=android.graphics.drawable.GradientDrawable().apply{setColor(0xe6223035.toInt());cornerRadius=dp(24).toFloat();setStroke(dp(1),0xff40534f.toInt())}; minHeight=0; minimumHeight=0; minWidth=0; minimumWidth=0; setPadding(dp(4),0,dp(4),0); textSize=13f; setOnClickListener { f() } }
 fun row()=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL; gravity=Gravity.CENTER_VERTICAL }
 fun LinearLayout.addButton(s:String,f:()->Unit){ addView(button(s,f),LinearLayout.LayoutParams(0,dp(42),1f)) }
 fun spinner()=Spinner(this,Spinner.MODE_DIALOG).apply { setBackgroundColor(0xff25343c.toInt()) }
 fun options(s:Spinner, labels:List<String>, callback:(Int)->Unit){ s.onItemSelectedListener=null; s.adapter=ArrayAdapter(this,android.R.layout.simple_spinner_dropdown_item,labels); s.onItemSelectedListener=object:android.widget.AdapterView.OnItemSelectedListener{override fun onNothingSelected(p:AdapterView<*>?){};override fun onItemSelected(p:AdapterView<*>?,v:View?,i:Int,id:Long){callback(i)}} }
 override fun onCreate(b:Bundle?){ super.onCreate(b); window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); back=prefs.getInt("back",5); forward=prefs.getInt("forward",10); pos=floatArrayOf(prefs.getFloat("p0",.75f),prefs.getFloat("p1",.9f)); sizes=floatArrayOf(prefs.getFloat("size0",20f),prefs.getFloat("size1",20f));offsets=longArrayOf(prefs.getLong("offset0",0),prefs.getLong("offset1",0));player=ExoPlayer.Builder(this).build(); root=FrameLayout(this).apply{setBackgroundColor(Color.BLACK)}; setContentView(root);root.setOnApplyWindowInsetsListener{v,insets->
 if(android.os.Build.VERSION.SDK_INT>=30){val bars=insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout());v.setPadding(if(full)0 else bars.left,if(full)0 else bars.top,if(full)0 else bars.right,if(full)0 else bars.bottom)}else{v.setPadding(if(full)0 else insets.systemWindowInsetLeft,if(full)0 else insets.systemWindowInsetTop,if(full)0 else insets.systemWindowInsetRight,if(full)0 else insets.systemWindowInsetBottom)};insets}; view=PlayerView(this).apply{player=this@MainActivity.player;useController=false;subtitleView?.visibility=View.GONE;resizeMode=AspectRatioFrameLayout.RESIZE_MODE_FIT}; root.addView(view,FrameLayout.LayoutParams(-1,-1));
 val detector=GestureDetector(this,object:GestureDetector.SimpleOnGestureListener(){override fun onDown(e:MotionEvent)=true;override fun onSingleTapConfirmed(e:MotionEvent):Boolean{if(!locked)showControls(!player.isPlaying || overlay.visibility!=View.VISIBLE); if(full)immersive();return true};override fun onDoubleTap(e:MotionEvent):Boolean{if(!locked)jump(if(e.x<root.width/2) -back else forward);return true}});view.setOnTouchListener{_,e->
 when(e.actionMasked){
 MotionEvent.ACTION_DOWN->{gestureX=e.x;gestureY=e.y;gestureMode=0;gestureBase=if(e.x<view.width/2){window.attributes.screenBrightness.takeIf{it>=0f}?:.5f}else player.volume;detector.onTouchEvent(e)}
 MotionEvent.ACTION_MOVE->{val dy=gestureY-e.y;if(full&&!locked&&(gestureMode!=0||kotlin.math.abs(dy)>dp(18)&&kotlin.math.abs(dy)>kotlin.math.abs(e.x-gestureX)*1.4f)){if(gestureMode==0){gestureMode=if(gestureX<view.width/2)1 else 2;val cancel=MotionEvent.obtain(e);cancel.action=MotionEvent.ACTION_CANCEL;detector.onTouchEvent(cancel);cancel.recycle()};val delta=dy/view.height.coerceAtLeast(1);if(gestureMode==1){window.attributes=window.attributes.apply{screenBrightness=(gestureBase+delta).coerceIn(.02f,1f)}}else{player.volume=(gestureBase+delta).coerceIn(0f,1f)};true}else detector.onTouchEvent(e)}
 else->if(gestureMode!=0){gestureMode=0;true}else detector.onTouchEvent(e)
 };true}
 captions=Array(2){i->text("",sizes[i]).apply caption@{gravity=Gravity.CENTER;setTextColor(if(i==0)Color.WHITE else 0xffffdf75.toInt());setShadowLayer(5f,1f,1f,Color.BLACK);setPadding(dp(12),dp(3),dp(12),dp(3));root.addView(this,FrameLayout.LayoutParams(-1,-2,Gravity.TOP));val gestures=GestureDetector(this@MainActivity,object:GestureDetector.SimpleOnGestureListener(){
 override fun onDown(e:MotionEvent)=true
 override fun onSingleTapUp(e:MotionEvent):Boolean{if(!locked)subtitleWord(this@caption,i,e,false);return true}
 override fun onLongPress(e:MotionEvent){if(!locked)subtitleWord(this@caption,i,e,true)}
 });setOnTouchListener{_,e->gestures.onTouchEvent(e);true}}}
 applyAppearance(); panel=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(8),dp(5),dp(8),dp(5));setBackgroundColor(0x990b1418.toInt())}; overlay=ScrollView(this).apply{addView(panel);isFillViewport=false}; root.addView(overlay,FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM)); root.addOnLayoutChangeListener{_,_,_,_,_,_,_,_,_->place();layoutVideo()}
 quick=LinearLayout(this).apply{orientation=1};more=LinearLayout(this).apply{orientation=1};panel.addView(quick);panel.addView(more)
 topBar=row(); root.addView(topBar,FrameLayout.LayoutParams(-1,dp(48),Gravity.TOP)); topBar.addButton("←"){if(full)toggleFull() else pickFilm()}; fileTitle=text("Film English",13f);fileTitle.isSingleLine=true;fileTitle.ellipsize=android.text.TextUtils.TruncateAt.END;topBar.addView(fileTitle,LinearLayout.LayoutParams(0,-1,3f));topBar.addButton("♫"){audioDialog()};topBar.addButton("EN"){subtitleDialog(0)};topBar.addButton("TR"){subtitleDialog(1)};topBar.addButton("⋮"){advancedMenu()}
 centerBar=row();root.addView(centerBar,FrameLayout.LayoutParams(dp(210),dp(56),Gravity.CENTER));backButton=button("−$back"){jump(-back)};centerBar.addView(backButton,LinearLayout.LayoutParams(0,-1,1f));play=button("▶"){if(player.isPlaying)player.pause() else player.play()};centerBar.addView(play,LinearLayout.LayoutParams(0,-1,1f));forwardButton=button("+$forward"){jump(forward)};centerBar.addView(forwardButton,LinearLayout.LayoutParams(0,-1,1f))
 portraitPlay=button("▶"){if(player.isPlaying)player.pause() else player.play()}.apply{visibility=View.GONE;textSize=18f;alpha=.72f;contentDescription="Oynat"};root.addView(portraitPlay,FrameLayout.LayoutParams(dp(48),dp(48),Gravity.BOTTOM or Gravity.END).apply{rightMargin=dp(12);bottomMargin=dp(8)})
 status=text("Film seç",12f);more.addView(status);clock=text("00:00 / 00:00",12f);quick.addView(clock);seek=SeekBar(this);seek.max=1000;quick.addView(seek,LinearLayout.LayoutParams(-1,dp(28)));seek.setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener{override fun onStartTrackingTouch(s:SeekBar){dragging=true;cancelHide()};override fun onStopTrackingTouch(s:SeekBar){if(player.duration>0)player.seekTo(player.duration*s.progress/1000);dragging=false;armHide()};override fun onProgressChanged(s:SeekBar,p:Int,u:Boolean){}})
 val controls=row();controls.addButton("Kilit"){locked=!locked;showControls(!locked);if(locked)Toast.makeText(this,"Kilidi açmak için geri tuşuna basın",0).show()};controls.addButton("Hız"){speedDialog()};controls.addButton("|◀"){navigate(-1)};controls.addButton("↻"){lastCue?.let{player.seekTo(it.start);player.play()}};controls.addButton("Döngü"){loop=!loop&&lastCue!=null;loopCue=if(loop)lastCue else null;Toast.makeText(this,if(loop)"Döngü açık" else "Döngü kapalı",0).show()};controls.addButton("▶|"){navigate(1)};controls.addButton("CC"){AlertDialog.Builder(this,AlertDialog.THEME_DEVICE_DEFAULT_DARK).setTitle("Son cümle").setMessage(lastTexts.joinToString("\n")).setPositiveButton("Kopyala"){_,_->(getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager).setPrimaryClip(ClipData.newPlainText("Cümle",lastTexts.joinToString("\n")))}.setNegativeButton("Kapat",null).show()};controls.addButton("⛶"){toggleFull()};quick.addView(controls)
 controls.getChildAt(6).setOnLongClickListener{learningDialog();true};(controls.getChildAt(6) as Button).text="Öğren";controls.getChildAt(6).setOnClickListener{learningDialog()}
 learningStatus=text("",14f).apply{setTextColor(0xffa5ebcd.toInt());gravity=Gravity.CENTER;visibility=View.GONE};quick.addView(learningStatus,0)
 last=text("Son cümle",15f);more.addView(last);audio=spinner();choices=Array(2){spinner()};more.visibility=View.GONE;expanded=false
 val open=row();open.addButton("Film seç"){pickFilm()};open.addButton("Ayarlar"){settingsDialog()};more.addView(open)
 player.addListener(object:Player.Listener{override fun onTracksChanged(t:Tracks){updateAudio(t)};override fun onIsPlayingChanged(p:Boolean){play.text=if(p)"Ⅱ" else "▶";portraitPlay.text=play.text;portraitPlay.contentDescription=if(p)"Duraklat" else "Oynat";if(p)armHide() else {cancelHide();if(!player.playWhenReady && uri!=null && !locked)showControls(true)}};override fun onPlayerError(e:PlaybackException){status.text="Oynatma hatası: ${e.errorCodeName}"}});buildWelcome();showControls(false);immersive();handler.post(tick)
 }
 fun buildWelcome(){
 welcome=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;gravity=Gravity.CENTER;setPadding(dp(28),dp(24),dp(28),dp(24));setBackgroundColor(0xff10191c.toInt())}
 val logo=ImageView(this).apply{setImageDrawable(packageManager.getApplicationIcon(packageName));scaleType=ImageView.ScaleType.FIT_CENTER}
 welcome.addView(logo,LinearLayout.LayoutParams(dp(96),dp(96)))
 fun line(value:String,size:Float,color:Int){welcome.addView(text(value,size).apply{gravity=Gravity.CENTER;setTextColor(color);setPadding(0,dp(8),0,dp(8))},LinearLayout.LayoutParams(-1,-2))}
 line("Film English",30f,Color.WHITE);line("Watch. Listen. Learn.",17f,0xffa5ebcd.toInt());line("Film izle, dinle, İngilizceni geliştir.",14f,Color.LTGRAY)
 welcome.addView(button("Film seç"){pickFilm()},LinearLayout.LayoutParams(-1,dp(54)).apply{topMargin=dp(24)})
 welcome.addView(button("Kaldığın yerden devam et"){val saved=prefs.getString("recent_uri",null);if(saved==null){pickFilm()}else{onActivityResult(7,RESULT_OK,Intent().setData(Uri.parse(saved))) }},LinearLayout.LayoutParams(-1,dp(48)).apply{topMargin=dp(12)})
 line("Cinema Edition • 3.4",12f,Color.LTGRAY);root.addView(welcome,FrameLayout.LayoutParams(-1,-1))
 }
 fun pickFilm(){startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply{type="video/*";addCategory(Intent.CATEGORY_OPENABLE)},7)}
 private var wordDialog:AlertDialog?=null
 private var wordTranslator:com.google.mlkit.nl.translate.Translator?=null
 private var wordRequest=0
 private var speech:android.speech.tts.TextToSpeech?=null
 private var speechReady=false
 private fun subtitleWord(v:TextView,i:Int,e:MotionEvent,group:Boolean){
  if(wordDialog!=null)return
  val layout=v.layout?:return
  val x=e.x-v.totalPaddingLeft+v.scrollX
  val y=e.y-v.totalPaddingTop+v.scrollY
  if(y<0||y>=layout.height)return
  val line=layout.getLineForVertical(y.toInt())
  if(x<layout.getLineLeft(line)||x>layout.getLineRight(line))return
  val offset=layout.getOffsetForHorizontal(line,x)
  val source=v.text.toString()
  val matches=Regex("[\\p{L}\\p{M}\\p{N}]+(?:['’–-][\\p{L}\\p{M}\\p{N}]+)*").findAll(source).toList()
  val hit=matches.indexOfFirst{offset in it.range};if(hit<0)return
  val resume=player.playWhenReady;val gen=generation
  stopLearning();player.pause();cancelHide()
  val content=LinearLayout(this).apply{orientation=1;setPadding(dp(18),dp(8),dp(18),dp(8))}
  val selection=text(matches[hit].value,20f);content.addView(selection)
  val result=text("",18f);content.addView(result)
  var left=hit;var right=hit;var translated=""
  fun translate(){
   val phrase=source.substring(matches[left].range.first,matches[right].range.last+1)
   selection.text=phrase;translated="";result.text="Çevriliyor…"
   val token=++wordRequest
   val client=wordTranslator?:return
   client.downloadModelIfNeeded(com.google.mlkit.common.model.DownloadConditions.Builder().build()).addOnSuccessListener{
    if(token==wordRequest&&wordDialog!=null)client.translate(phrase).addOnSuccessListener{value->if(token==wordRequest&&wordDialog!=null){translated=value;result.text=value}}.addOnFailureListener{if(token==wordRequest&&wordDialog!=null)result.text="Çeviri başarısız. Tekrar deneyin."}
   }.addOnFailureListener{if(token==wordRequest&&wordDialog!=null)result.text="Çeviri modeli hazır değil. İlk indirme için internet gerekli."}
  }
  val range=row();range.addButton("← Ekle"){if(left>0){left--;translate()}};range.addButton("Tek kelime"){left=hit;right=hit;translate()};range.addButton("Ekle →"){if(right<matches.lastIndex){right++;translate()}};content.addView(range)
  content.addView(button("İngilizce telaffuz"){val value=if(i==0)selection.text.toString() else translated;if(value.isNotBlank()){if(speechReady){val engine=speech;val lang=engine?.setLanguage(java.util.Locale.US);if(lang!=null&&lang>=0)engine?.speak(value,android.speech.tts.TextToSpeech.QUEUE_FLUSH,null,"word") else Toast.makeText(this,"İngilizce ses paketi gerekli",0).show()}else Toast.makeText(this,"Ses motoru hazırlanıyor",0).show()}})
  content.addView(button("Cümle öğrenme araçları"){val c=cueAt(tracks.getOrNull(selected[i])?.cues.orEmpty(),player.currentPosition-offsets[i]);if(c!=null){wordDialog?.setOnDismissListener{closeWord(false,gen)};wordDialog?.dismiss();cueActions(c,i)}})
  if(speech==null)speech=android.speech.tts.TextToSpeech(this){status->speechReady=status==android.speech.tts.TextToSpeech.SUCCESS}
  val options=com.google.mlkit.nl.translate.TranslatorOptions.Builder().setSourceLanguage(if(i==0)"en" else "tr").setTargetLanguage(if(i==0)"tr" else "en").build()
  wordTranslator=com.google.mlkit.nl.translate.Translation.getClient(options)
  val dialog=AlertDialog.Builder(this,AlertDialog.THEME_DEVICE_DEFAULT_DARK).setTitle(if(i==0)"İngilizce → Türkçe" else "Türkçe → İngilizce").setView(scrollContent(content)).setPositiveButton("Kapat",null).create()
  wordDialog=dialog;dialog.setOnDismissListener{closeWord(resume,gen)};dialog.show()
  if(group&&right<matches.lastIndex)right++
  translate()
 }
 private fun closeWord(resume:Boolean,gen:Int){wordRequest++;wordDialog=null;wordTranslator?.close();wordTranslator=null;speech?.stop();if(resume&&foreground&&!isFinishing&&gen==generation)player.play();armHide()}
 fun canAutoHide()=::overlay.isInitialized && uri!=null && !locked && !dragging && !touchingControls && player.isPlaying && wordDialog==null && hasWindowFocus() && overlay.visibility==View.VISIBLE
 fun cancelHide(){handler.removeCallbacks(hideTask);hideArmed=false}
 fun armHide(){cancelHide();if(canAutoHide()){hideArmed=true;handler.postDelayed(hideTask,3000)}}
 override fun dispatchTouchEvent(ev:MotionEvent):Boolean{if(ev.actionMasked==MotionEvent.ACTION_DOWN){touchingControls=true;cancelHide()};val handled=super.dispatchTouchEvent(ev);if(ev.actionMasked==MotionEvent.ACTION_UP||ev.actionMasked==MotionEvent.ACTION_CANCEL){touchingControls=false;armHide()};return handled}
 fun showControls(show:Boolean){overlay.visibility=if(show && uri!=null)View.VISIBLE else View.GONE;topBar.visibility=overlay.visibility;centerBar.visibility=overlay.visibility;updatePortraitPlay();root.post{layoutVideo();place()}; if(show)armHide() else cancelHide()}
 fun toggleFull(){full=!full;requestedOrientation=if(full)android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED;showControls(!full);layoutVideo();immersive()}
 override fun onBackPressed(){if(locked){locked=false;showControls(true)}else if(full)toggleFull() else super.onBackPressed()}
 fun portraitMode()=!full && resources.configuration.orientation==android.content.res.Configuration.ORIENTATION_PORTRAIT
 fun updatePortraitPlay(){if(!::portraitPlay.isInitialized)return;val portrait=portraitMode();portraitPlay.visibility=if(portrait && uri!=null && !locked)View.VISIBLE else View.GONE;play.visibility=if(portrait)View.INVISIBLE else View.VISIBLE}
 fun layoutVideo(){if(!::centerBar.isInitialized||!::portraitPlay.isInitialized)return;updatePortraitPlay();val rh=(root.height-root.paddingTop-root.paddingBottom).coerceAtLeast(0);val rw=(root.width-root.paddingLeft-root.paddingRight).coerceAtLeast(0);val available=if(portraitMode() && uri!=null && !locked)(rh-dp(64)).coerceAtLeast(0) else rh;val h=if(full)rh else minOf(available,(rw*9f/16f).toInt());val lp=view.layoutParams as FrameLayout.LayoutParams;if(lp.height!=h){lp.height=h;view.layoutParams=lp};val oh=minOf((if(full)rh-dp(48) else available-h).coerceAtLeast(0),dp(116));val op=overlay.layoutParams as FrameLayout.LayoutParams;val g=if(full)Gravity.BOTTOM else Gravity.TOP;val m=if(full)0 else h;if(op.gravity!=g||op.topMargin!=m||op.height!=oh){op.gravity=g;op.topMargin=m;op.height=oh;overlay.layoutParams=op};val target=if(full)(rh-oh)/3 else h/3;centerBar.translationY=(target-rh/2).toFloat()}
 fun audioDialog(){val opts=audioOptions;if(opts.isEmpty()){Toast.makeText(this,"Ses kanalı bulunamadı",0).show();return};AlertDialog.Builder(this,AlertDialog.THEME_DEVICE_DEFAULT_DARK).setTitle("Film dili").setSingleChoiceItems(opts.mapIndexed{i,p->"${lang(p.first.getTrackFormat(p.second).language)} • ${i+1}"}.toTypedArray(),opts.indexOfFirst{it.first.isTrackSelected(it.second)}){d,i->val(g,j)=opts[i];player.trackSelectionParameters=player.trackSelectionParameters.buildUpon().clearOverridesOfType(C.TRACK_TYPE_AUDIO).setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup,listOf(j))).build();filmKey("audio")?.let{prefs.edit().putString(it,g.getTrackFormat(j).language?:"").apply()};d.dismiss();armHide()}.setNegativeButton("Kapat",null).show()}
 fun subtitleDialog(i:Int){AlertDialog.Builder(this,AlertDialog.THEME_DEVICE_DEFAULT_DARK).setTitle(if(i==0)"İngilizce altyazı" else "Türkçe altyazı").setSingleChoiceItems((listOf("Kapalı")+tracks.map{it.label}).toTypedArray(),selected[i]+1){d,j->selected[i]=j-1;filmKey("sub$i")?.let{prefs.edit().putString(it,tracks.getOrNull(j-1)?.label?:"OFF").apply()};lastTexts[i]="";lastCue=null;loop=false;d.dismiss();armHide()}.setNegativeButton("Kapat",null).show()}
 fun speedDialog(){val rates=listOf(.5f,.75f,.85f,1f,1.25f,1.5f,2f);AlertDialog.Builder(this,AlertDialog.THEME_DEVICE_DEFAULT_DARK).setTitle("Oynatma hızı").setItems(rates.map{"${it}x"}.toTypedArray()){_,i->player.setPlaybackSpeed(rates[i]);filmKey("speed")?.let{prefs.edit().putFloat(it,rates[i]).apply()}}.show()}
 lateinit var learningStatus:TextView
 fun learningButton(label:String,action:()->Unit)=button(label,action).apply{textSize=13f;setTextColor(0xff102b22.toInt());background=android.graphics.drawable.GradientDrawable().apply{setColor(0xffa5ebcd.toInt());cornerRadius=dp(14).toFloat()}}
 fun scrollContent(content:View)=ScrollView(this).apply{if(content is LinearLayout){for(i in 0 until content.childCount){val v=content.getChildAt(i);if(v is Button){v.layoutParams=LinearLayout.LayoutParams(-1,dp(48)).apply{topMargin=dp(6);bottomMargin=dp(6)}}}};isFillViewport=false;addView(content);setPadding(dp(16),dp(8),dp(16),dp(8))}
 fun menuDialog(title:String,labels:List<String>,actions:List<()->Unit>){cancelHide();val l=LinearLayout(this).apply{orientation=1};val d=AlertDialog.Builder(this,AlertDialog.THEME_DEVICE_DEFAULT_DARK).setTitle(title).setView(scrollContent(l)).setNegativeButton("Kapat",null).create();labels.forEachIndexed{i,label->l.addView(button(label){d.dismiss();actions[i]()}.apply{textSize=16f;gravity=Gravity.CENTER_VERTICAL;setPadding(dp(16),0,dp(12),0)},LinearLayout.LayoutParams(-1,dp(52)).apply{bottomMargin=dp(6)})};d.show()}
 private var fullAiCancel: java.util.concurrent.atomic.AtomicBoolean? = null
 private var aiScanning=false
 private var exportText:String?=null
 private fun aiFile(u:Uri,i:Int)=if(i==0)FullSubtitle.file(this,u) else TurkishSubtitle.file(this,u)
 private fun aiLabel(i:Int)=if(i==0)"İngilizce AI" else "Türkçe AI"
 private fun savedAi(u:Uri):List<Track> = (0..1).mapNotNull { i ->
  val cues=runCatching{AiSrt.read(aiFile(u,i))}.getOrDefault(emptyList())
  if(cues.isEmpty())null else Track(aiLabel(i),cues)
 }
 private fun sourceTrack(i:Int):Track? {
  val prefix=if(i==0)"İngilizce" else "Türkçe"
  return tracks.getOrNull(selected[i])?.takeIf{it.cues.isNotEmpty() && (it.label.startsWith(prefix)||it.label.startsWith("SRT "))}
   ?:tracks.filter{it.label.startsWith(prefix)&&it.cues.isNotEmpty()}.maxByOrNull{it.cues.size}
 }
 private fun activateAi(i:Int,cues:List<Cue>){
  val label=aiLabel(i); val old=tracks.indexOfFirst{it.label==label}
  if(old>=0){tracks=tracks.toMutableList().apply{set(old,Track(label,cues))};selected[i]=old}
  else {tracks=tracks+Track(label,cues);selected[i]=tracks.lastIndex}
  filmKey("sub$i")?.let{prefs.edit().putString(it,label).apply()}
 }
 fun aiManager(){
  val u=uri?:return
  if(AiWorkService.busy||fullAiCancel!=null||aiScanning){Toast.makeText(this,"Altyazı işlemi sürüyor",0).show();return}
  val en=sourceTrack(0);val tr=sourceTrack(1)
  val labels=mutableListOf("Eksik altyazıları oluştur (EN + TR)","Sadece İngilizce oluştur / aç","Sadece Türkçe oluştur / aç","AI modelini yönet")
  val actions=mutableListOf<()->Unit>({runAi(true,true)},{runAi(true,false)},{runAi(false,true)},{ModelDownloader.show(this)})
  for(i in 0..1){if(sourceTrack(i)!=null){labels.add(if(i==0)"İngilizce SRT dışa aktar" else "Türkçe SRT dışa aktar");actions.add{exportAi(i)}}}
  labels.add("AI altyazılarını sil / yeniden oluştur");actions.add{AlertDialog.Builder(this).setTitle("AI altyazıları silinsin mi?").setMessage("Yalnızca bu filmin AI altyazıları ve yarım işlemleri silinir. Gömülü altyazılar ve modeller korunur.").setNegativeButton("Vazgeç",null).setPositiveButton("Sil"){_,_->clearAi(u)}.show()}
  menuDialog("AI Altyazı • EN: ${if(en!=null)"Hazır" else "Eksik"} • TR: ${if(tr!=null)"Hazır" else "Eksik"}",labels,actions)
 }
 private fun clearAi(u:Uri){
  val old=selected.map{tracks.getOrNull(it)?.label};for(i in 0..1){val f=aiFile(u,i);for(suffix in listOf("",".partial",".checkpoint",".audio-track",".bak",".new")){java.io.File(f.path+suffix).delete()}}
  tracks=tracks.filter{it.label!=aiLabel(0)&&it.label!=aiLabel(1)}
  for(i in 0..1){selected[i]=tracks.indexOfFirst{it.label==old[i]};if(selected[i]<0)selected[i]=tracks.indexOfFirst{it.label.startsWith(if(i==0)"İngilizce" else "Türkçe")};filmKey("sub$i")?.let{prefs.edit().putString(it,tracks.getOrNull(selected[i])?.label?:"OFF").apply()}}
  stopLearning();loop=false;loopCue=null;lastCue=null;lastTexts=arrayOf("","");Toast.makeText(this,"AI altyazıları silindi",0).show()
 }
 private fun exportAi(i:Int){val t=sourceTrack(i)?:return;exportText=AiSrt.encode(t.cues);startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).apply{type="application/x-subrip";addCategory(Intent.CATEGORY_OPENABLE);putExtra(Intent.EXTRA_TITLE,(fileTitle.text.toString().substringBeforeLast('.')+if(i==0)".en.srt" else ".tr.srt"))},9)}
 private fun runAi(wantEn:Boolean,wantTr:Boolean, audioIndex:Int?=null){
  if(Build.VERSION.SDK_INT>=33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED){requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS),93)}
  val u=uri?:return;if(AiWorkService.busy||fullAiCancel!=null||aiScanning)return
  val en=sourceTrack(0);val tr=sourceTrack(1)
  val needTr=wantTr&&tr==null;val needEn=(wantEn||needTr)&&en==null
  if(!needEn&&!needTr){for(i in 0..1){if((i==0&&wantEn)||(i==1&&wantTr)){val t=sourceTrack(i)?:continue;selected[i]=tracks.indexOf(t);filmKey("sub$i")?.let{prefs.edit().putString(it,t.label).apply()}}};Toast.makeText(this,"Mevcut altyazılar hazır",0).show();return}
  val model=ModelDownloader.modelFile(this);if(needEn&&!model.isFile){ModelDownloader.show(this);return}
  val duration=player.duration;if(needEn&&duration<=0){Toast.makeText(this,"Film süresi henüz hazır değil",0).show();return}
  if(needEn && audioIndex==null){
   val audio=try{AudioExtractor.audioTracks(this,u)}catch(e:Exception){Toast.makeText(this,"Ses kanalları okunamadı: ${e.message}",Toast.LENGTH_LONG).show();return}
   if(audio.isEmpty()){Toast.makeText(this,"Ses kanalı bulunamadı",Toast.LENGTH_LONG).show();return}
   val english=audio.filter{it.english}
   if(english.size==1){runAi(wantEn,wantTr,english.first().index);return}
   val choices=if(english.isNotEmpty()) english else audio.filter{it.unknown}
   if(choices.isEmpty()){AlertDialog.Builder(this).setTitle("İngilizce ses bulunamadı").setMessage("Bu filmde İngilizce olarak etiketlenmiş veya dili belirtilmemiş ses kanalı yok.").setPositiveButton("Tamam",null).show();return}
   val genAtChoice=generation
   AlertDialog.Builder(this).setTitle(if(english.isEmpty()) "İngilizce ses kanalını seç" else "İngilizce ses seçenekleri").setItems(choices.map{it.label()}.toTypedArray()){_,i->if(generation==genAtChoice && uri==u)runAi(wantEn,wantTr,choices[i].index)}.setNegativeButton("Vazgeç",null).show();return
  }
  val gen=generation;stopLearning();player.pause();val cancel=java.util.concurrent.atomic.AtomicBoolean(false);fullAiCancel=cancel
  val label=text("Hazırlanıyor…",16f).apply{setPadding(dp(16),dp(12),dp(16),dp(12))};val bar=ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal).apply{max=100}
  val layout=LinearLayout(this).apply{orientation=1;addView(label);addView(bar)}
  val d=AlertDialog.Builder(this).setTitle("AI Altyazı").setView(layout).setCancelable(false).setNegativeButton("Durdur",null).create();d.show();d.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener{cancel.set(true);it.isEnabled=false;label.text="Mevcut işlem bitince duracak…"}
  window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
  fun update(p:Int,msg:String){AiWorkService.progress(p,msg);runOnUiThread{if(!isDestroyed&&!cancel.get()){bar.progress=p.coerceIn(0,100);label.text=msg}}}
  try { AiWorkService.launch(applicationContext,cancel){
   var english=en?.cues.orEmpty();var generatedEn:List<Cue>?=null;var generatedTr:List<Cue>?=null
   val message=try{
    if(needEn){val started=SystemClock.elapsedRealtime();val f=FullSubtitle.run(applicationContext,u,model,duration,{cancel.get()},audioIndex){ms,count->val p=(ms*100/duration).toInt().coerceIn(0,99);val eta=if(ms>0)(duration-ms).coerceAtLeast(0)*(SystemClock.elapsedRealtime()-started)/ms/1000 else 0;update(if(needTr)p*80/100 else p,"İngilizce • %$p • $count altyazı\nTahmini kalan: ${eta/60} dk ${eta%60} sn")};english=AiSrt.read(f);check(english.isNotEmpty()){ "İngilizce SRT boş" };generatedEn=english}
    if(cancel.get())throw java.util.concurrent.CancellationException()
    if(needTr){update(if(needEn)80 else 0,"Türkçe model hazırlanıyor…");generatedTr=TurkishSubtitle.run(applicationContext,u,english,{cancel.get()}){n,total->val p=n*100/total;update(if(needEn)80+p/5 else p,"Türkçe • $n / $total • %$p")}}
    "Altyazılar hazır."
   }catch(e:Exception){if(cancel.get())"Durduruldu. Kaydedilen bölümler korunuyor." else "AI hatası: ${e.message}"}catch(e:LinkageError){"Whisper bağlantı hatası: ${e.message}"}
   AiWorkService.complete(message)
   runOnUiThread{fullAiCancel=null;if(!isDestroyed)window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);if(!isDestroyed&&!isFinishing){d.dismiss();if(gen==generation){generatedEn?.let{activateAi(0,it)};generatedTr?.let{activateAi(1,it)};if(wantEn&&generatedEn==null&&en!=null)selected[0]=tracks.indexOf(en);if(wantTr&&generatedTr==null&&tr!=null)selected[1]=tracks.indexOf(tr)};AlertDialog.Builder(this).setTitle("AI Altyazı").setMessage(message).setPositiveButton("Tamam",null).show()}}
  } } catch(e:Exception){fullAiCancel=null;window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);d.dismiss();Toast.makeText(this,"AI servisi: ${e.message}",Toast.LENGTH_LONG).show()}
 }
 fun advancedMenu(){val labels=mutableListOf("Oynatıcı ayarları","Altyazı görünümü","Altyazı geçmişi");val actions=mutableListOf<()->Unit>({settingsDialog()},{appearance()},{history()});extraMenu(labels,actions);labels.add("AI Altyazı Yöneticisi");actions.add{aiManager()};menuDialog("Film English • Menü",labels,actions)}
 fun extraMenu(labels:MutableList<String>,actions:MutableList<()->Unit>){labels.add("Akıllı öğrenme");actions.add{learningDialog()};labels.add("Shadowing ayarları");actions.add{shadowSettings()};labels.add("Harici SRT");actions.add{pickSrt()};labels.add("A–B tekrar");actions.add{abDialog()};labels.add("Çalışma istatistikleri");actions.add{statsDialog()}}
 fun applyAppearance(){for(i in 0..1){captions[i].setTextColor(prefs.getInt("color$i",if(i==0)Color.WHITE else 0xffffdf75.toInt()));captions[i].setBackgroundColor(prefs.getInt("alpha$i",0) shl 24);captions[i].setShadowLayer(prefs.getFloat("shadow$i",5f),1f,1f,Color.BLACK)}}
 fun appearance(){val l=LinearLayout(this).apply{orientation=1};val colors=intArrayOf(Color.WHITE,0xffffdf75.toInt(),0xffa5ebcd.toInt(),0xff8dc9ff.toInt(),0xffff9999.toInt());for(i in 0..1){l.addView(text(if(i==0)"İngilizce" else "Türkçe"));val r=row();colors.forEach{c->r.addView(button("●"){prefs.edit().putInt("color$i",c).apply();applyAppearance()}.apply{setTextColor(c)},LinearLayout.LayoutParams(0,dp(44),1f))};l.addView(r);l.addView(text("Arka plan"));l.addView(SeekBar(this).apply{max=255;progress=prefs.getInt("alpha$i",0);setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener{override fun onStartTrackingTouch(s:SeekBar){};override fun onStopTrackingTouch(s:SeekBar){};override fun onProgressChanged(s:SeekBar,p:Int,u:Boolean){if(u){prefs.edit().putInt("alpha$i",p).apply();applyAppearance()}}})});l.addView(button("Gölge aç / kapat"){prefs.edit().putFloat("shadow$i",if(prefs.getFloat("shadow$i",5f)>0)0f else 5f).apply();applyAppearance()})};l.addView(button("Boyut ve gecikme"){captionSettings()});l.addView(button("Konum ve mesafe"){positionDialog()});AlertDialog.Builder(this,AlertDialog.THEME_DEVICE_DEFAULT_DARK).setTitle("Altyazı görünümü").setView(scrollContent(l)).setPositiveButton("Kapat",null).show()}
 fun history(){val primary=currentList();val secondary=tracks.getOrNull(selected[1])?.cues.orEmpty();val l=LinearLayout(this).apply{orientation=1};val q=EditText(this).apply{hint="Cümle ara"};val list=ListView(this);l.addView(q);l.addView(list,LinearLayout.LayoutParams(-1,0,1f));var matches=emptyList<Cue>();fun refresh(){val term=q.text.toString();matches=primary.filter{c->c.text.contains(term,true)||secondary.any{it.start<c.end&&it.end>c.start&&it.text.contains(term,true)}}.take(500);list.adapter=ArrayAdapter(this,android.R.layout.simple_list_item_1,matches.map{c->time(c.start)+"  "+c.text+"\n"+secondary.firstOrNull{it.start<c.end&&it.end>c.start}?.text.orEmpty()})};val d=AlertDialog.Builder(this,AlertDialog.THEME_DEVICE_DEFAULT_DARK).setTitle("Altyazı geçmişi / arama").setView(l).setNegativeButton("Kapat",null).create();q.addTextChangedListener(object:android.text.TextWatcher{override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int){};override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int){refresh()};override fun afterTextChanged(e:android.text.Editable?){}});list.setOnItemClickListener{_,_,i,_->player.seekTo(matches[i].start);d.dismiss()};refresh();d.show();d.window?.setLayout((resources.displayMetrics.widthPixels*0.92f).toInt(),(resources.displayMetrics.heightPixels*0.85f).toInt())}

 var learningLanguage=0;var shadowCount=0;var learningCue:Cue?=null;var learningStage=0;var learningMode=0;var originalSpeed=1f;var shadowWaiting=false;var learningGuardUntil=0L
 fun stopLearning(){if(learningCue!=null)player.setPlaybackSpeed(originalSpeed);learningCue=null;shadowWaiting=false}
 fun startLearning(i:Int,chosen:Cue?=null,language:Int=if(selected[0]>=0)0 else 1){stopLearning();val c=chosen;if(c==null){Toast.makeText(this,"Önce altyazılı bir cümle oynatın",0).show();return};loop=false;abStart=null;abEnd=null;learningCue=c;learningLanguage=language;shadowCount=0;learningMode=i;learningStage=0;originalSpeed=player.playbackParameters.speed;player.setPlaybackSpeed(if(i==0).75f else if(i==2)prefs.getFloat("shadowSpeed",.85f) else 1f);player.seekTo((c.start+offsets[learningLanguage]-500).coerceAtLeast(0));learningGuardUntil=SystemClock.elapsedRealtime()+500;player.play();showControls(true)}
 fun chooseLearning(mode:Int){val cues=currentList();if(cues.isEmpty()){Toast.makeText(this,"Önce altyazı seçin",0).show();return};stopLearning();player.pause();val t=player.currentPosition-offsets[if(selected[0]>=0)0 else 1];val index=cues.indexOfLast{it.start<=t}.coerceAtLeast(0);val l=LinearLayout(this).apply{orientation=1};val q=EditText(this).apply{hint="Cümle ara";isSingleLine=true};val list=ListView(this);l.addView(q);l.addView(list,LinearLayout.LayoutParams(-1,dp(180)));var matches=cues;fun refresh(){val term=q.text.toString();matches=if(term.isBlank())cues else cues.filter{it.text.contains(term,true)};list.adapter=ArrayAdapter(this,android.R.layout.simple_list_item_1,matches.map{time(it.start)+"  "+it.text});if(term.isBlank())list.setSelection((index-2).coerceAtLeast(0))};val d=AlertDialog.Builder(this,AlertDialog.THEME_DEVICE_DEFAULT_DARK).setTitle("Çalışacağın cümleyi seç").setView(l).setNegativeButton("İptal",null).create();q.addTextChangedListener(object:android.text.TextWatcher{override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int){};override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int){refresh()};override fun afterTextChanged(e:android.text.Editable?){}});list.setOnItemClickListener{_,_,i,_->val chosen=matches[i];d.dismiss();startLearning(mode,chosen)};refresh();d.show()}

 fun cueActions(c:Cue,i:Int){stopLearning();player.pause();menuDialog(c.text,listOf("Tekrar dinle","Yavaş tekrar","Shadowing","Akıllı öğrenme","Shadowing ayarları","Filme devam"),listOf({player.seekTo((c.start+offsets[i]-500).coerceAtLeast(0));player.play()},{startLearning(0,c,i)},{startLearning(2,c,i)},{startLearning(1,c,i)},{shadowSettings()},{player.play()}))}
 fun shadowSettings(){val l=LinearLayout(this).apply{orientation=1};fun choice(label:String,values:List<String>,index:Int,save:(Int)->Unit){l.addView(text(label,16f));val sp=spinner();l.addView(sp,LinearLayout.LayoutParams(-1,dp(48)));options(sp,values,save);sp.setSelection(index)};val counts=listOf(1,3,5,10);choice("Tekrar sayısı",counts.map{it.toString()},counts.indexOf(prefs.getInt("shadowCount",3)).coerceAtLeast(0)){prefs.edit().putInt("shadowCount",counts[it]).apply()};val waits=listOf(3,5,8,10,15);choice("Konuşma süresi (sn)",waits.map{it.toString()},waits.indexOf(prefs.getInt("shadowWait",5)).coerceAtLeast(0)){prefs.edit().putInt("shadowWait",waits[it]).apply()};val speeds=listOf(.75f,.85f,1f);choice("Dinleme hızı",speeds.map{"${it}x"},speeds.indexOf(prefs.getFloat("shadowSpeed",.85f)).coerceAtLeast(0)){prefs.edit().putFloat("shadowSpeed",speeds[it]).apply()};l.addView(CheckBox(this).apply{text="Bitince filme devam et";isChecked=prefs.getBoolean("shadowAuto",false);setOnCheckedChangeListener{_,v->prefs.edit().putBoolean("shadowAuto",v).apply()}});AlertDialog.Builder(this,AlertDialog.THEME_DEVICE_DEFAULT_DARK).setTitle("Shadowing ayarları").setView(scrollContent(l)).setPositiveButton("Kapat",null).show()}
 fun learningDialog(){menuDialog("Akıllı öğrenme",listOf("Akıllı tekrar • 0.75 / 0.90 / 1.0","Dinle • Anla • Kontrol et","Shadowing • Sesli tekrar","Öğrenmeyi durdur"),listOf({chooseLearning(0)},{chooseLearning(1)},{chooseLearning(2)},{stopLearning()}))}
 fun learningTick(t:Long){val c=learningCue?:return;val offset=offsets[learningLanguage];if(shadowWaiting||SystemClock.elapsedRealtime()<learningGuardUntil)return;if(t<c.end+offset+250)return;if(learningMode==2){shadowWaiting=true;player.pause();shadowCount++;val wait=prefs.getInt("shadowWait",5);val count=prefs.getInt("shadowCount",3);val d=AlertDialog.Builder(this,AlertDialog.THEME_DEVICE_DEFAULT_DARK).setTitle("Şimdi sesli tekrar et • $shadowCount/$count").setMessage(c.text).setPositiveButton("Bitir"){_,_->stopLearning();player.play()}.setNegativeButton("Tekrar"){_,_->shadowWaiting=false;player.seekTo((c.start+offset-500).coerceAtLeast(0));learningGuardUntil=SystemClock.elapsedRealtime()+500;player.play()}.setOnCancelListener{stopLearning()}.create();d.show();handler.postDelayed({if(d.isShowing&&learningCue===c&&shadowWaiting&&foreground){d.dismiss();if(shadowCount>=count){stopLearning();if(prefs.getBoolean("shadowAuto",false))player.play()}else{shadowWaiting=false;player.seekTo((c.start+offset-500).coerceAtLeast(0));learningGuardUntil=SystemClock.elapsedRealtime()+500;player.play()}}},wait*1000L);return};learningStage++;if(learningStage>=3){stopLearning();return};if(learningMode==0)player.setPlaybackSpeed(if(learningStage==1).9f else 1f);player.seekTo((c.start+offset-500).coerceAtLeast(0))}

 var abStart:Long?=null;var abEnd:Long?=null
 fun abDialog(){AlertDialog.Builder(this,AlertDialog.THEME_DEVICE_DEFAULT_DARK).setTitle("A–B tekrar").setItems(arrayOf("A: başlangıcı işaretle","B: bitişi işaretle ve tekrarla","A–B kapat")){_,i->when(i){0->{abStart=player.currentPosition;abEnd=null};1->{val a=abStart;if(a!=null&&player.currentPosition>a){stopLearning();loop=false;abEnd=player.currentPosition;player.seekTo(a);player.play()}else Toast.makeText(this,"Önce A noktasını seçin",0).show()};2->{abStart=null;abEnd=null}}}.show()}
 fun pickSrt(){if(uri==null)return;startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply{type="*/*";addCategory(Intent.CATEGORY_OPENABLE)},8)}
 fun importSrt(u:Uri){val gen=generation;thread{try{val raw=contentResolver.openInputStream(u)?.bufferedReader()?.use{it.readText()}?:error("Dosya açılamadı");val re=Regex("(\\d{2}:\\d{2}:\\d{2}[,.]\\d{3})\\s*-->\\s*(\\d{2}:\\d{2}:\\d{2}[,.]\\d{3})");fun ms(v:String):Long{val a=v.split(':',',','.').map{it.toLong()};return ((a[0]*60+a[1])*60+a[2])*1000+a[3]};val cues=raw.replace("\r","").split(Regex("\\n\\s*\\n")).mapNotNull{b->val m=re.find(b)?:return@mapNotNull null;val a=ms(m.groupValues[1]);val e=ms(m.groupValues[2]);val t=b.substring(m.range.last+1).trim();if(e>a&&t.isNotBlank())Cue(a,e,t) else null}.sortedBy{it.start};runOnUiThread{if(gen==generation){if(cues.isEmpty())Toast.makeText(this,"Geçerli SRT bulunamadı",0).show() else {tracks=tracks+Track("SRT ${u.lastPathSegment}",cues);AlertDialog.Builder(this,AlertDialog.THEME_DEVICE_DEFAULT_DARK).setTitle("Altyazı kanalı").setItems(arrayOf("İngilizce","Türkçe")){_,i->selected[i]=tracks.lastIndex}.show()}}}}catch(e:Exception){runOnUiThread{Toast.makeText(this,"SRT: ${e.message}",0).show()}}}}

 var watchedMs=0L;var statsClock=0L
 fun statsTick(){val now=SystemClock.elapsedRealtime();if(statsClock>0&&player.isPlaying)watchedMs+=(now-statsClock).coerceIn(0,250);statsClock=now;if(watchedMs>=5000){prefs.edit().putLong("studyMs",prefs.getLong("studyMs",0)+watchedMs).apply();watchedMs=0}}
 fun statsDialog(){AlertDialog.Builder(this,AlertDialog.THEME_DEVICE_DEFAULT_DARK).setTitle("Çalışma istatistikleri").setMessage("Toplam oynatma süresi: "+time(prefs.getLong("studyMs",0)+watchedMs)+"\nBu film: "+time(player.currentPosition)).setPositiveButton("Kapat",null).show()}
 fun cueAt(cues:List<Cue>,t:Long):Cue?{var lo=0;var hi=cues.size-1;var best=-1;while(lo<=hi){val mid=(lo+hi) ushr 1;if(cues[mid].start<=t){best=mid;lo=mid+1}else hi=mid-1};return if(best>=0)cues[best].takeIf{it.end>t} else null}

 fun settingsDialog(){val labels=arrayOf("Film seç","Sarma ayarı","Altyazı konumu","Altyazı boyutu / gecikme","Sığdır / doldur","Kanal bilgileri");AlertDialog.Builder(this,AlertDialog.THEME_DEVICE_DEFAULT_DARK).setTitle("Film English").setItems(labels){_,i->when(i){0->pickFilm();1->skipDialog();2->positionDialog();3->captionSettings();4->view.resizeMode=if(view.resizeMode==AspectRatioFrameLayout.RESIZE_MODE_FIT)AspectRatioFrameLayout.RESIZE_MODE_ZOOM else AspectRatioFrameLayout.RESIZE_MODE_FIT;5->AlertDialog.Builder(this,AlertDialog.THEME_DEVICE_DEFAULT_DARK).setMessage(status.text).setPositiveButton("Tamam",null).show()}}.show()}
 fun captionSettings(){val l=LinearLayout(this).apply{orientation=1};for(i in 0..1){l.addView(text(if(i==0)"İngilizce" else "Türkçe",18f));fun adjust(label:String,value:()->String,change:(Int)->Unit){l.addView(text(label));val r=row();val v=text(value(),16f).apply{gravity=Gravity.CENTER};r.addButton("−"){change(-1);v.text=value()};r.addView(v,LinearLayout.LayoutParams(0,dp(48),2f));r.addButton("+"){change(1);v.text=value()};l.addView(r)};adjust("Yazı boyutu",{sizes[i].toInt().toString()}){d->sizes[i]=(sizes[i]+d).coerceIn(12f,48f);captions[i].textSize=sizes[i];saveCaptionSettings();place()};adjust("Gecikme (100 ms)",{ "${offsets[i]} ms" }){d->offsets[i]=(offsets[i]+d*100L).coerceIn(-30000L,30000L);saveCaptionSettings()}};AlertDialog.Builder(this,AlertDialog.THEME_DEVICE_DEFAULT_DARK).setTitle("Altyazı ayarları").setView(scrollContent(l)).setPositiveButton("Kapat",null).show()}

 fun time(ms:Long):String{val n=ms.coerceAtLeast(0)/1000;return "%02d:%02d:%02d".format(n/3600,n/60%60,n%60)}
 fun immersive(){if(android.os.Build.VERSION.SDK_INT>=30){window.setDecorFitsSystemWindows(false);window.insetsController?.let{c->if(full){c.systemBarsBehavior=WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE;c.hide(WindowInsets.Type.systemBars())}else c.show(WindowInsets.Type.systemBars())}}else window.decorView.systemUiVisibility=if(full)5894 else 1792;root.requestApplyInsets()}
 override fun onWindowFocusChanged(hasFocus:Boolean){super.onWindowFocusChanged(hasFocus);if(hasFocus){immersive();armHide()}else cancelHide()}
 override fun onConfigurationChanged(newConfig:android.content.res.Configuration){super.onConfigurationChanged(newConfig);root.post{layoutVideo();place();immersive()}}
 fun jump(s:Int){player.seekTo((player.currentPosition+s*1000L).coerceIn(0,player.duration.takeIf{it>0}?:Long.MAX_VALUE))}
 fun place(){if(!::captions.isInitialized||!::overlay.isInitialized)return;val limit=(view.height-if(full&&overlay.visibility==View.VISIBLE)overlay.height else 0).coerceAtLeast(0);val second=(limit-captions[1].height).coerceAtLeast(0)*pos[1];captions[1].translationY=second;captions[0].translationY=minOf((limit-captions[0].height).coerceAtLeast(0)*pos[0],if(captions[1].visibility==View.VISIBLE)(second-captions[0].height-dp(3)).coerceAtLeast(0f) else limit.toFloat())}
 fun savePositions(){prefs.edit().putFloat("p0",pos[0]).putFloat("p1",pos[1]).apply()}
 fun positionDialog(){val l=LinearLayout(this).apply{orientation=1};for(i in 0..1){l.addView(text("Altyazı ${i+1}"));l.addView(SeekBar(this).apply{max=100;progress=(pos[i]*100).toInt();setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener{override fun onStartTrackingTouch(s:SeekBar){};override fun onStopTrackingTouch(s:SeekBar){savePositions()};override fun onProgressChanged(s:SeekBar,p:Int,u:Boolean){if(u){pos[i]=p/100f;place()}}})})};l.addView(button("İkisi altta") {pos=floatArrayOf(.78f,.91f);place();savePositions()});l.addView(button("Yer değiştir"){pos=floatArrayOf(pos[1],pos[0]);place();savePositions()});AlertDialog.Builder(this,AlertDialog.THEME_DEVICE_DEFAULT_DARK).setTitle("Altyazı konumu").setView(scrollContent(l)).setPositiveButton("Tamam",null).show()}
 fun skipDialog(){val l=LinearLayout(this).apply{orientation=1};val a=EditText(this).apply{inputType=2;setText(back.toString())};val b=EditText(this).apply{inputType=2;setText(forward.toString())};l.addView(text("Geri (saniye)"));l.addView(a);l.addView(text("İleri (saniye)"));l.addView(b);AlertDialog.Builder(this,AlertDialog.THEME_DEVICE_DEFAULT_DARK).setView(scrollContent(l)).setPositiveButton("Kaydet"){_,_->back=(a.text.toString().toIntOrNull()?:5).coerceIn(1,120);forward=(b.text.toString().toIntOrNull()?:10).coerceIn(1,120);prefs.edit().putInt("back",back).putInt("forward",forward).apply();backButton.text="−${back} sn";forwardButton.text="+${forward} sn"}.show()}
 fun lang(s:String?)=when(s?.lowercase()){ "eng","en"->"İngilizce";"tur","tr"->"Türkçe";else->s?:"Dil bilinmiyor"}
 fun updateAudio(t:Tracks){
 val opts=t.groups.filter{it.type==C.TRACK_TYPE_AUDIO}.flatMap{g->(0 until g.length).filter{g.isTrackSupported(it)}.map{g to it}}
 audioOptions=opts
 val labels=opts.mapIndexed{i,p->"${lang(p.first.getTrackFormat(p.second).language)} • ${i+1}"}
 val signature=opts.map{it.first.mediaTrackGroup.id+":"+it.second}.joinToString("|")+labels.joinToString("|")
 val actual=opts.indexOfFirst{it.first.isTrackSelected(it.second)}
 audioSignature=signature
 }
 override fun onActivityResult(r:Int,c:Int,d:Intent?){super.onActivityResult(r,c,d);if(r==9){val payload=exportText;exportText=null;if(c==RESULT_OK&&payload!=null){try{val dest=d?.data?:error("Dosya seçilmedi");contentResolver.openOutputStream(dest,"wt")?.use{it.write(payload.toByteArray(Charsets.UTF_8))}?:error("Dosya açılamadı");Toast.makeText(this,"SRT kaydedildi",0).show()}catch(e:Exception){Toast.makeText(this,"SRT: ${e.message}",0).show()}};return};if(r==8&&c==RESULT_OK){d?.data?.let{importSrt(it)};return};if(r!=7||c!=RESULT_OK)return;val u=d?.data?:return;saveFilm();stopLearning();abStart=null;abEnd=null;uri=u;welcome.visibility=View.GONE;view.visibility=View.VISIBLE;prefs.edit().putString("recent_uri",u.toString()).apply();showControls(true);layoutVideo();fileTitle.text=u.lastPathSegment?.substringAfterLast('/')?:"Film English";try{contentResolver.takePersistableUriPermission(u,Intent.FLAG_GRANT_READ_URI_PERMISSION)}catch(_:Exception){};val gen=++generation;aiScanning=true;tracks=emptyList();selected=intArrayOf(-1,-1);lastCue=null;loop=false;loopCue=null;lastTexts=arrayOf("","");last.text="Son cümle";choices.forEach{options(it,listOf("Taranıyor…")){}};audioOptions=emptyList();audioSignature="";player.setMediaItem(MediaItem.fromUri(u));player.trackSelectionParameters=player.trackSelectionParameters.buildUpon().clearOverridesOfType(C.TRACK_TYPE_AUDIO).setTrackTypeDisabled(C.TRACK_TYPE_TEXT,true).setPreferredAudioLanguage(prefs.getString("$u::audio","eng")?:"eng").build();player.setPlaybackSpeed(prefs.getFloat("$u::speed",1f));player.prepare();player.seekTo(prefs.getLong(u.toString(),0));player.play();status.text="Gömülü altyazılar taranıyor…";thread{try{val result=(runCatching{Mp4Text.extract(this,u).ifEmpty{extract(u)}}.getOrElse{runCatching{extract(u)}.getOrDefault(emptyList())})+savedAi(u);runOnUiThread{if(gen==generation){aiScanning=false;tracks=result;for(i in 0..1){val target=if(i==0)"İngilizce" else "Türkçe";val best=result.indices.filter{result[it].label.startsWith(target)}.maxByOrNull{result[it].cues.size}?:-1;val saved=prefs.getString("$u::sub$i",null);selected[i]=if(saved=="OFF")-1 else if(saved!=null)result.indexOfFirst{it.label==saved}.takeIf{it>=0}?:best else best};status.text="${result.size} gömülü metin kanalı • ${result.sumOf{it.cues.size}} cümle"}}}catch(e:Exception){runOnUiThread{if(gen==generation){aiScanning=false;status.text="Altyazı okuma hatası: ${e.message}"}}}}}
 fun extract(u:Uri):List<Track>{val result=mutableListOf<Track>();val ex=MediaExtractor();try{ex.setDataSource(this,u,null);for(i in 0 until ex.trackCount){val f=ex.getTrackFormat(i);val mime=f.getString(MediaFormat.KEY_MIME)?:continue;if(mime!="application/x-quicktime-tx3g"&&mime!="text/3gpp"&&mime!="application/tx3g")continue;ex.selectTrack(i);ex.seekTo(0,MediaExtractor.SEEK_TO_PREVIOUS_SYNC);val cues=mutableListOf<Cue>();val buf=java.nio.ByteBuffer.allocate(1024*1024);var previous:Pair<Long,String>?=null;while(true){buf.clear();val n=ex.readSampleData(buf,0);if(n<0)break;val time=ex.sampleTime/1000;previous?.let{if(it.second.isNotBlank()&&time>it.first)cues.add(Cue(it.first,time,it.second))};val len=if(n>=2)((buf.get(0).toInt() and 255) shl 8)+(buf.get(1).toInt() and 255) else 0;val bytes=ByteArray(len.coerceAtMost((n-2).coerceAtLeast(0)));if(bytes.isNotEmpty()){buf.position(2);buf.get(bytes)};val str=if(bytes.size>=2&&((bytes[0].toInt() and 255)==254||(bytes[0].toInt() and 255)==255))String(bytes,Charsets.UTF_16) else String(bytes,Charsets.UTF_8);previous=time to str.trim();if(!ex.advance())break};previous?.let{if(it.second.isNotBlank())cues.add(Cue(it.first,it.first+3000,it.second))};ex.unselectTrack(i);result.add(Track("${lang(if(f.containsKey(MediaFormat.KEY_LANGUAGE))f.getString(MediaFormat.KEY_LANGUAGE) else null)} #${i+1} (${cues.size})",cues))}}finally{ex.release()};return result}
 fun currentList()=tracks.getOrNull(selected[0])?.cues?:tracks.getOrNull(selected[1])?.cues?:emptyList()
 fun navigate(dir:Int){val l=currentList();if(l.isEmpty()){Toast.makeText(this,"Altyazı seçilmedi",0).show();return};val t=player.currentPosition;val c=if(dir<0)l.lastOrNull{it.start<t-350} else l.firstOrNull{it.start>t+350};c?.let{player.seekTo(it.start);lastCue=it;if(loop)loopCue=it}}
 val tick=object:Runnable{override fun run(){val t=player.currentPosition;if(!hideArmed&&canAutoHide())armHide();statsTick();if(::learningStatus.isInitialized){learningStatus.visibility=if(learningCue!=null)View.VISIBLE else View.GONE;learningStatus.text=when(learningMode){2->if(shadowWaiting)"Şimdi sen konuş" else "Shadowing • Dinle";1->listOf("Dinle • Altyazısız","Anla • İngilizce","Kontrol et • Çift altyazı")[learningStage.coerceIn(0,2)];else->"Akıllı tekrar • ${learningStage+1}/3"}};if(SystemClock.elapsedRealtime()-lastSave>=5000){lastSave=SystemClock.elapsedRealtime();saveFilm()};clock.text="${time(t)} / ${time(player.duration)}";for(i in 0..1){val c=cueAt(tracks.getOrNull(selected[i])?.cues.orEmpty(),t-offsets[i]);if(captions[i].text.toString()!=(c?.text?:""))captions[i].text=c?.text?:"";captions[i].visibility=if(c==null||uri==null||(learningCue!=null&&learningMode==1&&(learningStage==0||learningStage==1&&i==1)))View.INVISIBLE else View.VISIBLE;if(c!=null){lastTexts[i]=c.text;if(i==0||selected[0]<0)lastCue=c}};last.text=lastTexts.joinToString("\n").ifBlank{"Son cümle —"};learningTick(t);if(abEnd?.let{t>=it}==true)abStart?.let{player.seekTo(it)};if(loop&&loopCue!=null&&t>=loopCue!!.end)player.seekTo(loopCue!!.start);if(!dragging&&player.duration>0)seek.progress=(1000*t/player.duration).toInt();place();handler.postDelayed(this,100)}}
 var foreground=true
 override fun onResume(){super.onResume();foreground=true}
 override fun onPause(){foreground=false;stopLearning();super.onPause();saveFilm();player.pause()}
 override fun onDestroy(){wordDialog?.setOnDismissListener(null);wordDialog?.dismiss();closeWord(false,generation);speech?.shutdown();speech=null;handler.removeCallbacksAndMessages(null);player.release();super.onDestroy()}
}
