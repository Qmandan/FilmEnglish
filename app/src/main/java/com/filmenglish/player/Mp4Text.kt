package com.filmenglish.player

import android.content.Context
import android.net.Uri
import java.io.RandomAccessFile
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.channels.FileChannel

/** Reads non-fragmented ISO BMFF timed text without loading video samples. */
@androidx.media3.common.util.UnstableApi
object Mp4Text {
 data class Box(val type:String,val start:Long,val end:Long)
 private class Reader(val ch:FileChannel,val base:Long,val size:Long){
  fun bytes(p:Long,n:Int):ByteArray { require(p>=0 && n>=0 && p<=size-n); val b=ByteBuffer.allocate(n); while(b.hasRemaining()){if(ch.read(b,base+p+b.position())<=0) error("Eksik MP4 verisi")};return b.array() }
  fun u(p:Long)=ByteBuffer.wrap(bytes(p,4)).int.toLong() and 0xffffffffL
  fun q(p:Long)=ByteBuffer.wrap(bytes(p,8)).long
  fun boxes(a:Long,b:Long):List<Box>{val out=mutableListOf<Box>();var p=a;while(p+8<=b){var n=u(p);val t=String(bytes(p+4,4),Charsets.US_ASCII);var h=8;if(n==1L){n=q(p+8);h=16};if(n==0L)n=b-p;require(n>=h && n<=b-p);out.add(Box(t,p+h,p+n));p+=n};return out}
  fun children(b:Box)=boxes(b.start,b.end)
  fun child(b:Box,t:String)=children(b).firstOrNull{it.type==t}
  fun need(b:Box,t:String)=child(b,t)?:error("MP4 tablosu eksik: $t")
  fun count(p:Long):Int=u(p).also{require(it<=2_000_000)}.toInt()
  fun scale(b:Box):Long=u(b.start+if(bytes(b.start,1)[0].toInt()==1)20 else 12).also{require(it>0)}
  fun read():List<MainActivity.Track>{val moov=boxes(0,size).firstOrNull{it.type=="moov"}?:error("MP4 moov bulunamadı");val movieScale=scale(need(moov,"mvhd"));val out=mutableListOf<MainActivity.Track>();for((index,tr) in children(moov).filter{it.type=="trak"}.withIndex()){
   val md=child(tr,"mdia")?:continue;val min=child(md,"minf")?:continue;val st=child(min,"stbl")?:continue;val desc=child(st,"stsd")?:continue;val entries=boxes(desc.start+8,desc.end);if(entries.none{it.type=="tx3g"})continue
   val mh=need(md,"mdhd");val ts=scale(mh);val lp=mh.start+if(bytes(mh.start,1)[0].toInt()==1)32 else 20;val lb=ByteBuffer.wrap(bytes(lp,2)).short.toInt() and 65535;val language=String(charArrayOf(((lb shr 10 and 31)+96).toChar(),((lb shr 5 and 31)+96).toChar(),((lb and 31)+96).toChar()));val label=when(language){"eng"->"İngilizce";"tur"->"Türkçe";else->language}
   val sz=need(st,"stsz");val fixed=u(sz.start+4);val n=count(sz.start+8);val sizes=LongArray(n){if(fixed>0)fixed else u(sz.start+12+4L*it)}
   val tt=need(st,"stts");val durations=LongArray(n);var k=0;for(i in 0 until count(tt.start+4)){val p=tt.start+8+8L*i;val c=count(p);val d=u(p+4);require(c<=n-k);repeat(c){durations[k++]=d}};require(k==n)
   val sc=need(st,"stsc");val rules=(0 until count(sc.start+4)).map{val p=sc.start+8+12L*it;Triple(u(p),count(p+4),u(p+8))};require(rules.isNotEmpty());val co=child(st,"co64")?:need(st,"stco");val wide=co.type=="co64";val chunks=count(co.start+4)
   var delay=0L;var mediaStart=0L;val el=child(tr,"edts")?.let{child(it,"elst")};if(el!=null){val v=bytes(el.start,1)[0].toInt()==1;for(i in 0 until count(el.start+4)){val p=el.start+8+(if(v)20L else 12L)*i;val d=if(v)q(p) else u(p);val m=if(v)q(p+8) else ByteBuffer.wrap(bytes(p+4,4)).int.toLong();if(m<0)delay+=d*1000/movieScale else {mediaStart=m;break}}}
   val cues=mutableListOf<MainActivity.Cue>();var sample=0;var time=0L;var rule=0;for(i in 0 until chunks){while(rule+1<rules.size && rules[rule+1].first<=i+1L)rule++;val r=rules[rule];var off=if(wide)q(co.start+8+8L*i) else u(co.start+8+4L*i);repeat(r.second){require(sample<n);val len=sizes[sample];val end=time+durations[sample];if(len>=2 && entries.getOrNull((r.third-1).toInt())?.type=="tx3g"){val h=bytes(off,2);val textLen=((h[0].toInt() and 255) shl 8)+(h[1].toInt() and 255);if(textLen>0 && textLen<=len-2){val raw=bytes(off+2,textLen);val bom=raw.size>=2 && ((raw[0].toInt() and 255)==254 || (raw[0].toInt() and 255)==255);val text=String(raw,if(bom)Charsets.UTF_16 else Charsets.UTF_8).trim();val a=delay+(time-mediaStart)*1000/ts;val b=delay+(end-mediaStart)*1000/ts;if(text.isNotBlank()&&b>maxOf(0L,a))cues.add(MainActivity.Cue(maxOf(0L,a),b,text))}};off+=len;time=end;sample++}};require(sample==n);out.add(MainActivity.Track("$label #${index+1} (${cues.size})",cues))
  };return out}
 }
 fun extract(context:Context,uri:Uri):List<MainActivity.Track>{val afd=context.contentResolver.openAssetFileDescriptor(uri,"r")?:error("Dosya açılamadı");afd.use{a->FileInputStream(a.fileDescriptor).use{f->val size=if(a.length>=0)a.length else f.channel.size()-a.startOffset;return Reader(f.channel,a.startOffset,size).read()}}}
}
