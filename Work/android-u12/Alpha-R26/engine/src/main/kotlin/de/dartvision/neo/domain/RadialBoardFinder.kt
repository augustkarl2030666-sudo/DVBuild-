package de.dartvision.neo.domain

import kotlin.math.*

data class RadialLineSegment(val x1:Double,val y1:Double,val x2:Double,val y2:Double) {
    init { require(listOf(x1,y1,x2,y2).all{it.isFinite()}&&hypot(x2-x1,y2-y1)>=1.0) }
}
data class RadialBoardHypothesis(val outline:List<FramePoint>,val support:RadialStructureSupport,val lineCenter:FramePoint)

/** Anonymous alternating-sector/ring family, never a profile or calibration proof.
 * Inputs are bounded grayscale pixels plus independent line proposals. Fourier
 * phase is used only for radial consistency, never interpreted as D20 orientation.
 */
object RadialBoardFinder {
    private const val N=160
    private val cosine=DoubleArray(N){cos(it*2*PI/N)}
    private val sine=DoubleArray(N){sin(it*2*PI/N)}
    private val basisC=DoubleArray(N){cos(it*20*PI/N)}
    private val basisS=DoubleArray(N){sin(it*20*PI/N)}
    private data class Line(val a:Double,val b:Double,val c:Double,val length:Double) {
        val directionBit = 1 shl floor(((atan2(a, -b) % PI + PI) % PI) * 8 / PI).toInt().coerceIn(0, 7)
    }
    private data class Center(val x:Double,val y:Double,val count:Int,val weight:Double)
    private data class Sample(val radius:Double,val u:Double,val v:Double,val amplitude:Double,val coherence:Double)
    private data class Ranked(val score:Double,val hypothesis:RadialBoardHypothesis)

    fun find(width:Int,height:Int,pixels:ByteArray,segments:List<RadialLineSegment>,diagnostic:((String)->Unit)?=null):List<RadialBoardHypothesis> {
        require(width in 1..320&&height in 1..320&&pixels.size==width*height)
        val centers = lineCenters(segments, width, height, diagnostic)
        val ranked=centers.mapNotNull{search(it,width,height,pixels,diagnostic)}.sortedByDescending{it.score}
        val result=mutableListOf<RadialBoardHypothesis>()
        for(item in ranked)if(result.none{overlap(it.outline,item.hypothesis.outline)>.55})result.add(item.hypothesis)
        return result.take(3)
    }

    fun proposeLineCenters(width: Int, height: Int, segments: List<RadialLineSegment>, diagnostic: ((String) -> Unit)? = null): List<FramePoint> =
        lineCenters(segments, width, height, diagnostic).map { FramePoint(it.x, it.y) }

    private fun lineCenters(segments: List<RadialLineSegment>, width: Int, height: Int, diagnostic: ((String) -> Unit)?): List<Center> {
        require(width in 1..320 && height in 1..320 && segments.size <= 4096)
        require(segments.all { it.x1 in 0.0..(width-1.0) && it.x2 in 0.0..(width-1.0) && it.y1 in 0.0..(height-1.0) && it.y2 in 0.0..(height-1.0) })
        val lines = segments.mapNotNull {
            val dx = it.x2 - it.x1
            val dy = it.y2 - it.y1
            val length = hypot(dx, dy)
            if (length < 12) null else Line(dy / length, -dx / length, (dx * it.y1 - dy * it.x1) / length, length)
        }.sortedByDescending { it.length }.take(80)
        if (lines.size < 12) {
            diagnostic?.invoke("radial insufficient lines=${lines.size}")
            return emptyList()
        }
        return centers(lines, width, height).also {
            diagnostic?.invoke("radial proposedLines=${segments.size} retainedLines=${lines.size} centers=$it")
        }
    }

    private fun centers(lines:List<Line>,width:Int,height:Int):List<Center> {
        val seeds=mutableListOf<Center>()
        for(i in lines.indices)for(j in i+1 until lines.size){
            val l=lines[i];val m=lines[j];val determinant=l.a*m.b-m.a*l.b
            if(abs(determinant)<.3)continue
            val x=(l.b*m.c-m.b*l.c)/determinant;val y=(l.c*m.a-m.c*l.a)/determinant
            if(x !in 2.0..(width-3.0)||y !in 2.0..(height-3.0))continue
            var supportCount = 0
            var directionBins = 0
            var weight = 0.0
            for (line in lines) {
                if (abs(line.a * x + line.b * y + line.c) < 3.0) {
                    supportCount++
                    directionBins = directionBins or line.directionBit
                    weight += line.length
                }
            }
            if (supportCount < 12 || Integer.bitCount(directionBins) < 6) continue
            seeds.add(Center(x, y, supportCount, weight))
        }
        val selected=mutableListOf<Center>()
        for(seed in seeds.sortedByDescending{it.weight}){
            if(selected.any{hypot(it.x-seed.x,it.y-seed.y)<10})continue
            val support=lines.filter{abs(it.a*seed.x+it.b*seed.y+it.c)<3.0}
            var aa=0.0;var ab=0.0;var bb=0.0;var ac=0.0;var bc=0.0
            for(line in support){val w=min(line.length,100.0);aa+=w*line.a*line.a;ab+=w*line.a*line.b;bb+=w*line.b*line.b;ac+=w*line.a*line.c;bc+=w*line.b*line.c}
            val d=aa*bb-ab*ab;if(d<1e-9)continue
            val x=(ab*bc-bb*ac)/d;val y=(ab*ac-aa*bc)/d
            if(x !in 2.0..(width-3.0)||y !in 2.0..(height-3.0))continue
            selected.add(Center(x,y,support.size,seed.weight))
            if(selected.size==3)break
        }
        return selected
    }

    private fun search(center:Center,width:Int,height:Int,pixels:ByteArray,diagnostic:((String)->Unit)?):Ranked? {
        var best:Ranked?=null
        val counts=IntArray(7)
        for(ratio in listOf(.40,.55,.70,.85,.90,1.0))for(degrees in if(ratio==1.0)listOf(0) else (0 until 180 step 15).toList()){
            val angle=degrees*PI/180;val c=cos(angle);val s=sin(angle)
            val dx=DoubleArray(N){cosine[it]*c-sine[it]*ratio*s}
            val dy=DoubleArray(N){cosine[it]*s+sine[it]*ratio*c}
            val maxRadius=min(min(center.x-2,width-3-center.x)/sqrt(c*c+ratio*ratio*s*s),
                min(center.y-2,height-3-center.y)/sqrt(s*s+ratio*ratio*c*c))
            if(maxRadius<46)continue
            val samples=mutableListOf<Sample>()
            // A 2px grid can straddle a real narrow ring minimum. Use 1px
            // samples and retain a >=2px supported run (three adjacent samples).
            for(r in 8..floor(maxRadius).toInt())samples.add(sample(r.toDouble(),center,dx,dy,width,pixels))
            for(r in 40..floor(maxRadius/1.12).toInt() step 2){
                val inner=samples.filter{it.radius in .30*r.. .50*r}
                val outer=samples.filter{it.radius in .72*r.. .90*r}
                val outside=samples.filter{it.radius in 1.02*r..1.12*r}
                val gap=samples.filter{it.radius in .50*r.. .75*r}
                if(inner.size<3||outer.size<3||outside.size<2||gap.size<2)continue
                fun coherent(band:List<Sample>)=band.count{it.coherence>=.65&&it.amplitude>=12}>=ceil(band.size*.8).toInt()
                if(!coherent(inner)||!coherent(outer)){counts[0]++;continue}
                val innerAmp=inner.map{it.amplitude}.average();val outerAmp=outer.map{it.amplitude}.average()
                val baseline=min(innerAmp,outerAmp)
                val run=gap.windowed(3).filter{values->values.all{it.amplitude<baseline*.45}}
                    .minByOrNull{values->values.sumOf{it.amplitude}}?:run{counts[1]++;continue}
                val gapRatio=run.sumOf{it.amplitude}/(3*baseline)
                val outsideRatio=outside.map{it.amplitude}.average()/outerAmp
                if(outsideRatio>=.35){counts[2]++;continue}
                val iu=inner.sumOf{it.u};val iv=inner.sumOf{it.v};val ou=outer.sumOf{it.u};val ov=outer.sumOf{it.v}
                val innerPhase=hypot(iu,iv)/inner.sumOf{hypot(it.u,it.v)}
                val outerPhase=hypot(ou,ov)/outer.sumOf{hypot(it.u,it.v)}
                val phase=(iu*ou+iv*ov)/(hypot(iu,iv)*hypot(ou,ov))
                if(!innerPhase.isFinite()||!outerPhase.isFinite()||!phase.isFinite()||innerPhase<.85||outerPhase<.85||phase<.80){counts[3]++;continue}
                if(!quadrants(r*.40,center,dx,dy,width,pixels)||!quadrants(r*.80,center,dx,dy,width,pixels)){counts[4]++;continue}
                counts[5]++
                val coherence=min(inner.map{it.coherence}.average(),outer.map{it.coherence}.average()).coerceIn(0.0,1.0)
                val score=coherence*2+(1-gapRatio)+(1-outsideRatio)
                if(best==null||score>best.score){
                    val outline=List(72){i->val t=i*2*PI/72;FramePoint(center.x+r*(cos(t)*c-sin(t)*ratio*s),center.y+r*(cos(t)*s+sin(t)*ratio*c))}
                    best=Ranked(score,RadialBoardHypothesis(outline,RadialStructureSupport(coherence,gapRatio.coerceIn(0.0,1.0),center.count,innerAmp,outerAmp),FramePoint(center.x,center.y)))
                }
            }
        }
        diagnostic?.invoke("radial search center=$center rejectedBandsGapOutsidePhaseQuadrantsAccepted=${counts.toList()} best=${best?.score}")
        return best
    }

    private fun sample(radius:Double,center:Center,dx:DoubleArray,dy:DoubleArray,width:Int,pixels:ByteArray):Sample {
        var sum=0.0;var square=0.0;var u=0.0;var v=0.0
        for(i in 0 until N){val x=(center.x+radius*dx[i]).roundToInt();val y=(center.y+radius*dy[i]).roundToInt()
            val value=(pixels[y*width+x].toInt() and 255).toDouble();sum+=value;square+=value*value;u+=value*basisC[i];v+=value*basisS[i]}
        u/=N;v/=N;val amplitude=2*hypot(u,v);val variance=max(0.0,square/N-(sum/N).pow(2))
        return Sample(radius,u,v,amplitude,if(variance>1e-6)(amplitude/sqrt(2*variance)).coerceIn(0.0,1.0) else 0.0)
    }

    private fun quadrants(radius:Double,center:Center,dx:DoubleArray,dy:DoubleArray,width:Int,pixels:ByteArray):Boolean {
        for(q in 0 until 4){
            val start=q*N/4;val values=DoubleArray(N/4){j->val i=start+j
                (pixels[(center.y+radius*dy[i]).roundToInt()*width+(center.x+radius*dx[i]).roundToInt()].toInt() and 255).toDouble()}
            val mean=values.average();var variance=0.0;var u=0.0;var v=0.0
            for(j in values.indices){val value=values[j]-mean;variance+=value*value;u+=value*basisC[start+j];v+=value*basisS[start+j]}
            variance/=values.size;val amplitude=2*hypot(u,v)/values.size
            if(amplitude<10||variance<1e-6||amplitude/sqrt(2*variance)<.5)return false
        }
        return true
    }

    private fun overlap(a:List<FramePoint>,b:List<FramePoint>):Double {
        fun box(p:List<FramePoint>)=listOf(p.minOf{it.x},p.minOf{it.y},p.maxOf{it.x},p.maxOf{it.y})
        val x=box(a);val y=box(b);val intersection=max(0.0,min(x[2],y[2])-max(x[0],y[0]))*max(0.0,min(x[3],y[3])-max(x[1],y[1]))
        return intersection/((x[2]-x[0])*(x[3]-x[1])+(y[2]-y[0])*(y[3]-y[1])-intersection)
    }
}
