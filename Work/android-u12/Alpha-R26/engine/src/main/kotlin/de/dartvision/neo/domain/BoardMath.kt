package de.dartvision.neo.domain

import kotlin.math.*

data class BoardPt(val x: Double, val y: Double)
data class BoardProfile(
    val name: String = "Steeldart 20 Segmente",
    val bullInner: Double = 6.35 / 170.0,
    val bullOuter: Double = 15.9 / 170.0,
    val tripleInner: Double = 99.0 / 170.0,
    val tripleOuter: Double = 107.0 / 170.0,
    val doubleInner: Double = 162.0 / 170.0,
    val doubleOuter: Double = 1.0
) {
    init {
        require(listOf(bullInner,bullOuter,tripleInner,tripleOuter,doubleInner,doubleOuter).all { it.isFinite() })
        require(0.0 < bullInner && bullInner < bullOuter && bullOuter < tripleInner &&
                tripleInner < tripleOuter && tripleOuter < doubleInner && doubleInner < doubleOuter)
    }
}

/** Coordinates normalized so the center is (0,0) and outer DOUBLE edge is radius 1. */
object BoardScoring {
    val numbers = intArrayOf(20,1,18,4,13,6,10,15,2,17,3,19,7,16,8,11,14,9,12,5)
    fun score(p: BoardPt, profile: BoardProfile = BoardProfile()): Hit = scoreAtRadius(hypot(p.x,p.y), profile) {
        val theta = atan2(p.x,-p.y) // clockwise, zero is D20
        numbers[((theta / (PI / 10)).roundToInt() + 20) % 20]
    }

    internal fun scoreInSector(radius: Double, sector: Int, profile: BoardProfile): Hit =
        scoreAtRadius(radius, profile) { numbers[sector] }

    private inline fun scoreAtRadius(radius: Double, profile: BoardProfile, number: () -> Int): Hit {
        if (!radius.isFinite() || radius > profile.doubleOuter + 1e-9) return Hit.MISS
        if (radius <= profile.bullInner) return Hit.BULLSEYE
        if (radius <= profile.bullOuter) return Hit.BULL
        val n = number()
        return when {
            radius >= profile.doubleInner -> Hit.double(n)
            radius in profile.tripleInner..profile.tripleOuter -> Hit.triple(n)
            else -> Hit.single(n)
        }
    }
}

/** Direct linear solve with h33=1, fitting 4 image landmarks to canonical D20/D6/D3/D11. */
class Homography private constructor(private val h: DoubleArray) {
    fun toBoard(p: BoardPt): BoardPt? {
        val d = h[6]*p.x+h[7]*p.y+1.0
        if (abs(d)<1e-10) return null
        val x=(h[0]*p.x+h[1]*p.y+h[2])/d
        val y=(h[3]*p.x+h[4]*p.y+h[5])/d
        return if (x.isFinite() && y.isFinite()) BoardPt(x,y) else null
    }
    fun score(pixel: BoardPt, profile: BoardProfile = BoardProfile()): Hit? = toBoard(pixel)?.let { BoardScoring.score(it,profile) }
    fun localBoardUnitsPerPixel(point: BoardPt): Double? {
        val a=toBoard(point) ?: return null
        val dx=toBoard(BoardPt(point.x+1, point.y)) ?: return null
        val dy=toBoard(BoardPt(point.x,point.y+1)) ?: return null
        return max(hypot(dx.x-a.x,dx.y-a.y),hypot(dy.x-a.x,dy.y-a.y))
    }
    fun reasonableDetail(point:BoardPt, minDoublePixels:Double=2.0, profile:BoardProfile=BoardProfile()):Boolean {
        val resolution=localBoardUnitsPerPixel(point) ?: return false
        return resolution>0 && (profile.doubleOuter-profile.doubleInner)/resolution>=minDoublePixels
    }
    companion object {
        fun fit(landmarks:List<BoardPt>, bull:BoardPt?=null):Homography? {
            if(landmarks.size!=4 || landmarks.any{ !it.x.isFinite()||!it.y.isFinite()}) return null
            val target=listOf(BoardPt(0.0,-1.0),BoardPt(1.0,0.0),BoardPt(0.0,1.0),BoardPt(-1.0,0.0))
            val a=Array(8){DoubleArray(9)}
            for(i in 0..3){
                val (x,y)=landmarks[i]; val (u,v)=target[i]
                a[2*i] = doubleArrayOf(x,y,1.0,0.0,0.0,0.0,-u*x,-u*y,u)
                a[2*i+1]=doubleArrayOf(0.0,0.0,0.0,x,y,1.0,-v*x,-v*y,v)
            }
            // Gaussian elimination with row pivoting. Ill-conditioned observations are rejected.
            for(i in 0..7){
                var pivot=i
                for(j in i+1..7) if(abs(a[j][i])>abs(a[pivot][i])) pivot=j
                if(abs(a[pivot][i])<1e-10) return null
                val tmp=a[pivot];a[pivot]=a[i];a[i]=tmp
                val d=a[i][i]; for(k in i..8)a[i][k]/=d
                for(j in 0..7) if(j!=i){ val f=a[j][i]; for(k in i..8)a[j][k]-=f*a[i][k] }
            }
            val result=Homography(DoubleArray(8){a[it][8]})
            val center=BoardPt(landmarks.map{it.x}.average(),landmarks.map{it.y}.average())
            if (bull!=null && (result.toBoard(bull)?.let{hypot(it.x,it.y)} ?: 100.0)>0.12) return null
            if (!result.reasonableDetail(center, 1.0)) return null
            if (landmarks.zip(target).any{ (p,t)->(result.toBoard(p)?.let {hypot(it.x-t.x,it.y-t.y) > 0.02} ?: true)}) return null
            return result
        }
    }
}
