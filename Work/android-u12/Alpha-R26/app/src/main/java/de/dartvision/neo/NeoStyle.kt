package de.dartvision.neo

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.*

object NeoStyle {
    val BLACK=Color.rgb(8,8,8); val PANEL=Color.rgb(27,29,32); val RED=Color.rgb(232,36,44)
    val GREEN=Color.rgb(38,218,154); val WHITE=Color.rgb(243,243,243)
    val MUTED=Color.rgb(172,178,184); val YELLOW=Color.rgb(255,211,65)
    fun dp(c:Context, n:Int)= (n*c.resources.displayMetrics.density+0.5f).toInt()
    fun background(color:Int=PANEL, border:Int=Color.rgb(77,79,85), radius:Int=6):GradientDrawable {
        val d=GradientDrawable(); d.setColor(color); d.cornerRadius=radius.toFloat();d.setStroke(2,border);return d
    }
    fun label(c:Context,text:String,size:Float=16f,color:Int=WHITE,bold:Boolean=false):TextView {
        val t=TextView(c);t.text=text;t.textSize=size;t.setTextColor(color)
        if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD)
        t.gravity=Gravity.CENTER_VERTICAL; t.setPadding(dp(c,4),dp(c,3),dp(c,4),dp(c,3))
        return t
    }
    fun button(c:Context,text:String,fill:Int=RED,onClick:()->Unit):Button {
        val b=Button(c);b.text=text;b.textSize=14f;b.isAllCaps=false;b.setTextColor(WHITE)
        b.background=background(fill,if(fill==RED)Color.rgb(255,77,77) else Color.GRAY,8)
        b.minHeight=dp(c,48);b.setPadding(dp(c,8),dp(c,6),dp(c,8),dp(c,6));b.setOnClickListener{onClick()}
        return b
    }
    fun card(c:Context,vertical:Boolean=true):LinearLayout {
        val l=LinearLayout(c);l.orientation=if(vertical)LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
        l.setPadding(dp(c,10),dp(c,8),dp(c,10),dp(c,8));l.background=background();return l
    }
    fun col(c:Context)=LinearLayout(c).apply{orientation=LinearLayout.VERTICAL;setBackgroundColor(BLACK)}
    fun row(c:Context)=LinearLayout(c).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL}
    fun space(c:Context,height:Int=7)=View(c).apply {layoutParams=LinearLayout.LayoutParams(1,dp(c,height))}
    fun edit(c:Context,hint:String):EditText = EditText(c).apply {
        setSingleLine(true);this.hint=hint;textSize=18f
        setTextColor(WHITE);setHintTextColor(MUTED)
        background=background(Color.rgb(31,32,34),Color.rgb(96,96,96))
        setPadding(dp(c,12),dp(c,12),dp(c,12),dp(c,12))
    }
    fun weighted(v:View,w:Float=1f):View =v.apply{layoutParams=LinearLayout.LayoutParams(0,LinearLayout.LayoutParams.MATCH_PARENT,w)}
    fun scroll(c:Context,root:View):ScrollView=ScrollView(c).apply{isFillViewport=true;addView(root)}
}
