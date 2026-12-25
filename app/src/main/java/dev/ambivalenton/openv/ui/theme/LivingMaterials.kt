// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.theme

import android.util.LruCache
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.geometry.isUnspecified
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader

import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath

import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp

import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.ambivalenton.openv.color.utilities.Hct
import dev.ambivalenton.openv.data.model.DesignLanguage
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sin

/*
 * Living materials: three surfaces that answer to where they stand on the screen.
 *
 *  - PEARL ("Perlmutt"): a film of interference colours, as on nacre, opal or a soap bubble.
 *  - GLAZE ("Glasur & Gold"): poured ceramic glaze; a broken corner is mended with gold (kintsugi).
 *  - SKY ("Himmelslicht"): every surface is a piece of sky with a glowing horizon at its foot.
 *
 * Their light depends only on the surface's position: scrolling and swiping move the colours, the glint in the gold and
 * the sun, and nothing is drawn while nothing moves – no clock, no sensor, no blur. All colours are derived from the
 * active scheme in HCT, so own colours work, and stay near the surface's brightness, so text keeps its contrast
 * (LivingMaterialTest). Quiet mode and high contrast leave the plain fill and the rim.
 */

/** The languages whose surfaces follow their position. */
val DesignLanguage.living:Boolean get()=this==DesignLanguage.PEARL || this==DesignLanguage.GLAZE || this==DesignLanguage.SKY

/** What a living material needs to know about its design. */
@Immutable data class LivingTones(val language:DesignLanguage,val dark:Boolean,val container:Color,val primary:Color,val secondary:Color)

internal fun LanguageInk.livingTones()=LivingTones(language,dark,container,primary,secondary)

private fun hct(c:Color)=Hct.fromInt(c.toArgb())
private fun tone(hue:Double,chroma:Double,tone:Double)=Color(Hct.from(((hue%360)+360)%360,chroma,tone).toInt())
/** The hue [t] of the way from [a] to [b] along the shorter arc of the colour wheel. */
private fun hueBetween(a:Double,b:Double,t:Double):Double {val d=((b-a+540)%360)-180;return a+d*t}

// ---- Colours ----------------------------------------------------------------------------------------

/** Five neighbouring interference colours, all close to the container's brightness. */
internal fun pearlFilm(t:LivingTones):List<Color> {
    val ground=hct(t.container).tone;val a=hct(t.primary).hue;val b=hct(t.secondary).hue
    // Dark yellow is mud: on dark surfaces the hues between copper and green step aside to one of the two.
    fun clean(hue:Double):Double {val h=((hue%360)+360)%360;return if(!t.dark || h !in 64.0..122.0) h else if(h<90) 58.0 else 128.0}
    val last=if(t.dark && clean(a-46)!=((a-46)%360+360)%360) a+46 else a-46
    val base=if(t.dark) (ground+13).coerceIn(18.0,26.0) else (ground-7).coerceIn(87.0,92.0)
    val chroma=if(t.dark) 34.0 else 19.0
    return listOf(tone(clean(a),chroma,base),tone(clean(hueBetween(a,b,.5)),chroma*.85,base+1.5),tone(clean(b),chroma,base),
        tone(clean(b+48),chroma*.9,base-1),tone(last,chroma,base+1))
}

/** The same colours where no text stands: bright and saturated, for rims, rules and lenses. */
internal fun pearlRim(t:LivingTones):List<Color> {
    val a=hct(t.primary).hue;val b=hct(t.secondary).hue;val base=if(t.dark) 72.0 else 76.0
    return listOf(tone(a,48.0,base),tone(hueBetween(a,b,.5),40.0,base+8),tone(b,48.0,base),tone(b+48,44.0,base+6),tone(a-46,46.0,base))
}

/** The gold in the cracks: the design's second colour as metal, bright enough to shine on its glaze. */
internal fun seamGold(t:LivingTones):Color {
    val s=hct(t.secondary)
    return tone(if(s.chroma<8) 84.0 else s.hue,s.chroma.coerceIn(44.0,62.0),if(t.dark) 76.0 else 62.0)
}

/** Glaze from the thin lip (top) to the pool at the foot. */
internal fun glazeBody(t:LivingTones):List<Color> {
    val c=hct(t.container);val hue=hct(t.primary).hue
    return if(t.dark) listOf(tone(c.hue,c.chroma+4,c.tone+7),t.container,tone(hueBetween(c.hue,hue,.25),c.chroma+6,(c.tone-4).coerceAtLeast(3.0)))
    else listOf(lerp(t.container,Color.White,.65f),t.container,tone(hue,13.0,(c.tone-7).coerceAtLeast(86.0)))
}

/** A piece of sky: zenith, the band between, the light above the horizon and the horizon itself. */
@Immutable internal data class SkyLight(val zenith:Color,val middle:Color,val low:Color,val glow:Color,val line:Color) {
    /** The colours text stands on. */
    val stops get()=listOf(zenith,middle,low)
}
internal fun skyLight(t:LivingTones):SkyLight {
    val c=hct(t.container);val sun=hct(t.primary).hue;val second=hct(t.secondary);val band=second.hue
    // As in a real dusk the light turns orange before it goes dark, and fades through grey, not through other hues.
    val ember=if(sun in 60.0..135.0) 60.0 else sun
    val apart=abs(((ember-band+540)%360)-180)/180
    return if(t.dark) SkyLight(tone(c.hue,c.chroma+4,(c.tone-1).coerceAtLeast(5.0)),tone(band,second.chroma.coerceIn(12.0,40.0),(c.tone+6).coerceIn(14.0,22.0)),
        tone(hueBetween(ember,band,.2),50.0*(1-.5*apart),(c.tone+16).coerceIn(23.0,29.0)),tone(hueBetween(sun,ember,.5),64.0,56.0),tone(sun,58.0,84.0))
    else SkyLight(tone(c.hue,8.0,97.0),tone(band,14.0,93.0),tone(hueBetween(ember,band,.15),18.0,91.0),tone(sun,40.0,80.0),tone(sun,54.0,70.0))
}

// ---- Nacre: the interference field --------------------------------------------------------------------

private const val FIELD_W=64
private const val FIELD_H=128
private const val TURN=2f*PI.toFloat()
private val fields=LruCache<List<Int>,ImageBitmap>(6)

/**
 * The film as a small picture that repeats without a seam: two layers of warped waves choose the colour (as the thickness of a film does), a third
 * lets the plain surface through, so the colours come and go. About eight thousand pixels, once per palette; the GPU scales
 * it up smoothly. [mist] = how much plain surface may show.
 */
internal fun pearlField(t:LivingTones,colors:List<Color> =pearlFilm(t),mist:Float=if(t.dark) .82f else .9f):ImageBitmap {
    val key=colors.map {it.toArgb()}+t.container.toArgb()
    fields.get(key)?.let {return it}
    // A cyclic palette of 128 steps; mixing in between is smooth enough for the eye and cheap here.
    val palette=IntArray(128) {i->
        val p=i/128f*colors.size;val k=floor(p).toInt()
        lerp(colors[k%colors.size],colors[(k+1)%colors.size],p-k).toArgb()
    }
    val plain=t.container.toArgb()
    val pixels=IntArray(FIELD_W*FIELD_H)
    for(y in 0 until FIELD_H) for(x in 0 until FIELD_W) {
        val u=TURN*x/FIELD_W;val v=TURN*y/FIELD_H
        val a=sin(u+v+.6f);val b=sin(u-v+1.1f*a+1.7f);val c=sin(2f*v+.9f*b+.4f)
        val phase=.5f+.20f*b+.13f*c+.08f*a+y/FIELD_H.toFloat()
        val color=palette[((phase-floor(phase))*128).toInt().coerceIn(0,127)]
        val clear=(.5f+.5f*sin(u+2f*v+.9f*c+.7f*b+3.1f)).let {it*it*(3-2*it)}*mist
        pixels[y*FIELD_W+x]=mixArgb(color,plain,clear)
    }
    return android.graphics.Bitmap.createBitmap(pixels,FIELD_W,FIELD_H,android.graphics.Bitmap.Config.ARGB_8888).asImageBitmap().also {fields.put(key,it)}
}

private fun mixArgb(a:Int,b:Int,t:Float):Int {
    fun channel(shift:Int):Int {val p=(a shr shift) and 0xff;val q=(b shr shift) and 0xff;return (p+(q-p)*t+.5f).toInt() shl shift}
    return (0xff shl 24) or channel(16) or channel(8) or channel(0)
}

// ---- Kintsugi: the mended corner ------------------------------------------------------------------------

/** A crack across a corner: the main seam, its side branches and the shard it cuts off. */
@Immutable internal class GoldSeam(val seam:Path,val branches:Path,val shard:Path,val nugget:Path)

/**
 * The seam at the top right corner of a surface [width] wide, or – with [lower] – at the bottom left. It keeps to the
 * margin of the surface, where no text stands. The same size always breaks the same way.
 */
internal fun goldSeam(width:Float,height:Float,unit:Float,lower:Boolean=false,scale:Float=1f):GoldSeam {
    val seed=(width/unit).toInt()*31+(height/unit).toInt()*17+if(lower) 7 else 0
    fun jitter(i:Int,by:Float):Float {val n=sin(seed*12.9898f+i*78.233f)*43758.547f;return ((n-floor(n))*2f-1f)*by}
    val u=unit*scale
    val reachX=min((74f+jitter(1,14f))*u,width*.42f);val reachY=min((50f+jitter(2,9f))*u,height*.72f)
    // Along the top edge, round the corner in a flat bow, down the side: points as distances from the corner.
    val raw=listOf(Offset(reachX,0f),Offset(reachX*.72f,reachY*.15f),Offset(reachX*.50f,reachY*.13f),Offset(reachX*.30f,reachY*.30f),
        Offset(reachX*.155f,reachY*.40f),Offset(reachX*.125f,reachY*.68f),Offset(0f,reachY))
    val points=raw.mapIndexed {i,p->
        val free=if(i==0 || i==raw.lastIndex) Offset.Zero else Offset(jitter(10+i,2.6f)*u,jitter(20+i,2.0f)*u)
        val q=p+free
        if(lower) Offset(q.x,height-q.y) else Offset(width-q.x,q.y)
    }
    val corner=if(lower) Offset(0f,height) else Offset(width,0f)
    val sx=if(lower) 1f else -1f;val sy=if(lower) -1f else 1f
    fun off(p:Offset,dx:Float,dy:Float)=Offset(p.x+sx*dx*u,p.y+sy*dy*u)
    val seam=Path().apply {moveTo(points[0].x,points[0].y);points.drop(1).forEach {lineTo(it.x,it.y)}}
    val branches=Path().apply {
        // Towards the corner and a short one outwards, both starting at a knee of the seam.
        points[3].let {moveTo(it.x,it.y);off(it,-9f,-5f).let {p->lineTo(p.x,p.y)};lineTo(corner.x,corner.y)}
        points[1].let {moveTo(it.x,it.y);off(it,8f,3.5f).let {p->lineTo(p.x,p.y)};off(it,17f,2.5f).let {p->lineTo(p.x,p.y)}}
    }
    val shard=Path().apply {moveTo(corner.x,corner.y);points.forEach {lineTo(it.x,it.y)};close()}
    val nugget=Path().apply {
        points[3].let {k->moveTo(k.x,k.y-2.3f*u);lineTo(k.x+2.9f*u,k.y+.4f*u);lineTo(k.x-.5f*u,k.y+2.3f*u);lineTo(k.x-2.6f*u,k.y);close()}
    }
    return GoldSeam(seam,branches,shard,nugget)
}

/** Gold as it catches the light: the bright glint wanders along the seam with [phase] (0…1 over the screen). */
internal fun goldGlint(gold:Color,phase:Float,from:Offset,to:Offset):Brush {
    val glint=(.15f+.7f*phase).coerceIn(.12f,.88f)
    return Brush.linearGradient(0f to lerp(gold,Color.Black,.16f),glint-.1f to gold,glint to lerp(gold,Color.White,.72f),
        glint+.1f to gold,1f to lerp(gold,Color.Black,.22f),start=from,end=to)
}

internal fun DrawScope.drawGoldSeam(seam:GoldSeam,gold:Color,shard:Color,phase:Float,area:Rect,scale:Float=1f) {
    val u=1.dp.toPx()*scale
    drawPath(seam.shard,shard)
    // A breath of shade below lifts the metal off the glaze.
    translate(0f,.9f*u) {drawPath(seam.seam,Color.Black.copy(alpha=.20f),style=Stroke(1.7f*u,cap=StrokeCap.Round,join=StrokeJoin.Round))}
    val brush=goldGlint(gold,phase,area.topLeft,area.bottomRight)
    drawPath(seam.branches,brush,style=Stroke(.9f*u,cap=StrokeCap.Round,join=StrokeJoin.Round))
    drawPath(seam.seam,brush,style=Stroke(1.8f*u,cap=StrokeCap.Round,join=StrokeJoin.Round))
    drawPath(seam.nugget,brush)
}

// ---- Drawing ------------------------------------------------------------------------------------------

/**
 * A living material on one surface of a given size. Shapes and colours are worked out once; [draw] only places the
 * light. The caller clips to the surface's outline.
 */
internal class LivingSurface(private val tones:LivingTones,private val box:Size,private val unit:Float,
    /** Size of the mended corner: smaller on low cards, whose text and arrow reach further out. */
    private val cut:Float=if(box.height<96*unit).66f else 1f) {
    private val film:Shader?=if(tones.language==DesignLanguage.PEARL) ImageShader(pearlField(tones),TileMode.Repeated,TileMode.Repeated) else null
    private val filmBrush=film?.let(::ShaderBrush)
    private val placement=android.graphics.Matrix()
    private val sky=if(tones.language==DesignLanguage.SKY) skyLight(tones) else null
    private val glaze=if(tones.language==DesignLanguage.GLAZE) glazeBody(tones) else emptyList()
    private val gold=if(glaze.isNotEmpty()) seamGold(tones) else Color.Unspecified
    // Small controls keep a clean glaze: a crack needs room to read as one.
    private val upper=if(glaze.isNotEmpty() && box.width>=150*unit && box.height>=52*unit) goldSeam(box.width,box.height,unit,scale=cut) else null
    private val lower=if(upper!=null && box.height>=128*unit) goldSeam(box.width,box.height,unit,lower=true,scale=.68f) else null

    /** [origin]: where the surface stands in the window, [stage]: the window's size. */
    fun DrawScope.draw(origin:Offset,stage:Size) {
        if(box.width<1f || box.height<1f) return
        val across=if(stage.width>0) ((origin.x+box.width/2)/stage.width).coerceIn(-1f,2f) else .5f
        val down=if(stage.height>0) ((origin.y+box.height/2)/stage.height).coerceIn(0f,1f) else .4f
        when(tones.language) {
            DesignLanguage.PEARL->drawPearl(origin,down)
            DesignLanguage.GLAZE->drawGlaze(across,down)
            DesignLanguage.SKY->drawSky(across,down)
            else->Unit
        }
    }

    private fun DrawScope.drawPearl(origin:Offset,down:Float) {
        // The film lies deeper than the surface: it follows only part of the way, so the colours run while scrolling.
        val cell=460f*unit/FIELD_W
        placement.setScale(cell,cell);placement.postTranslate(-origin.x*.85f,-origin.y*.85f)
        film?.setLocalMatrix(placement)
        filmBrush?.let {drawRect(it,size=box)}
        // One soft band of light, slanting, on its way across the surface.
        val x=box.width*(-.1f+1.2f*down);val reach=(box.width*.30f).coerceAtLeast(40*unit)
        drawRect(Brush.linearGradient(listOf(Color.Transparent,Color.White.copy(alpha=if(tones.dark).07f else .55f),Color.Transparent),
            Offset(x-reach,0f),Offset(x+reach,reach*.9f)),size=box)
    }

    private fun DrawScope.drawGlaze(across:Float,down:Float) {
        val h=box.height
        // Thin at the lip, even in the middle, pooled at the foot – measured in dp, so tall cards stay calm.
        val lip=min(34*unit,h*.42f);val pool=min(46*unit,h*.45f)
        drawRect(Brush.verticalGradient(0f to glaze[0],lip/h to glaze[1],1f-pool/h to glaze[1],1f to glaze[2],startY=0f,endY=h),size=box)
        // The window's reflection in the glossy glaze.
        val r=min(box.width*.5f,170*unit);val c=Offset(box.width*(.12f+.16f*(1f-down)),-r*.42f)
        drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha=if(tones.dark).10f else .7f),Color.Transparent),c,r),r,c)
        val shard=tones.secondary.copy(alpha=if(tones.dark).13f else .11f)
        val phase=(down*.75f+across.coerceIn(0f,1f)*.25f)
        upper?.let {drawGoldSeam(it,gold,shard,phase,Rect(box.width-86*unit*cut,0f,box.width,58*unit*cut),cut)}
        lower?.let {drawGoldSeam(it,gold,shard,1f-phase,Rect(0f,h-40*unit,58*unit,h),.8f)}
    }

    private fun DrawScope.drawSky(across:Float,down:Float) {
        val s=sky ?: return;val w=box.width;val h=box.height
        drawRect(Brush.verticalGradient(0f to s.zenith,.52f to s.middle,1f to s.low,startY=0f,endY=h),size=box)
        // The sun stands below the edge and moves along it: with the pages sideways, with the list down the screen.
        val sun=Offset(w*(.18f+.5f*down+.16f*across),h)
        val rx=(w*.46f).coerceAtLeast(30*unit);val ry=min(h*.62f,54*unit)
        translate(sun.x,sun.y) {
            // A flat, wide glow: a round gradient, pressed down.
            withFlat(ry/rx) {drawCircle(Brush.radialGradient(listOf(s.glow.copy(alpha=if(tones.dark).42f else .38f),s.glow.copy(alpha=if(tones.dark).13f else .14f),Color.Transparent),Offset.Zero,rx),rx,Offset.Zero)}
        }
        drawHorizon(s,sun.x,h,w,unit,tones.dark)
    }
}

private inline fun DrawScope.withFlat(ratio:Float,block:DrawScope.()->Unit) {
    drawContext.canvas.save();drawContext.canvas.scale(1f,ratio);block();drawContext.canvas.restore()
}

/** The bright line of the horizon along [y], strongest at the sun and fading to both sides. */
internal fun DrawScope.drawHorizon(s:SkyLight,sun:Float,y:Float,w:Float,unit:Float,dark:Boolean) {
    val reach=w*.62f
    fun light(color:Color,strength:Float)=Brush.horizontalGradient(listOf(color.copy(alpha=0f),color.copy(alpha=strength),color.copy(alpha=0f)),sun-reach,sun+reach)
    drawRect(light(s.line,if(dark).30f else .24f),Offset(0f,y-3.6f*unit),Size(w,3.6f*unit))
    drawRect(light(lerp(s.line,Color.White,if(dark).45f else .1f),.95f),Offset(0f,y-1.3f*unit),Size(w,1.3f*unit))
}

// ---- Modifier -----------------------------------------------------------------------------------------

/** The material under a surface's content, following the surface on its way across the screen. */
internal fun Modifier.livingMaterial(shape:Shape,tones:LivingTones):Modifier=this then LivingMaterialElement(shape,tones)

private data class LivingMaterialElement(val shape:Shape,val tones:LivingTones):ModifierNodeElement<LivingMaterialNode>() {
    override fun create()=LivingMaterialNode(shape,tones)
    override fun update(node:LivingMaterialNode)=node.update(shape,tones)
    override fun InspectorInfo.inspectableProperties() {name="livingMaterial";properties["language"]=tones.language}
}

private class LivingMaterialNode(private var shape:Shape,private var tones:LivingTones):Modifier.Node(),DrawModifierNode,GlobalPositionAwareModifierNode {
    private var origin=Offset.Unspecified
    private var stage=Size.Zero
    private var surface:LivingSurface?=null
    private var drawn=Size.Unspecified
    private var density=0f
    private var direction=LayoutDirection.Ltr
    private val outline=Path()

    fun update(shape:Shape,tones:LivingTones) {
        if(this.shape==shape && this.tones==tones) return
        this.shape=shape;this.tones=tones;surface=null;invalidateDraw()
    }

    override fun onGloballyPositioned(coordinates:LayoutCoordinates) {
        val at=coordinates.positionInRoot()
        val root=coordinates.findRootCoordinates().size
        // Whole pixels are enough: springs that settle in fractions must not redraw the surface.
        if(origin.isUnspecified || abs(at.x-origin.x)>=1f || abs(at.y-origin.y)>=1f || root.width.toFloat()!=stage.width || root.height.toFloat()!=stage.height) {
            origin=at;stage=Size(root.width.toFloat(),root.height.toFloat());invalidateDraw()
        }
    }

    override fun ContentDrawScope.draw() {
        if(size.width>=1f && size.height>=1f) {
            if(surface==null || size!=drawn || this@draw.density!=this@LivingMaterialNode.density || layoutDirection!=direction) {
                drawn=size;this@LivingMaterialNode.density=this@draw.density;direction=layoutDirection
                outline.reset();outline.addOutline(shape.createOutline(size,layoutDirection,this))
                surface=LivingSurface(tones,size,this@draw.density)
            }
            clipPath(outline) {surface?.run {draw(if(origin.isSpecified) origin else Offset.Zero,stage)}}
        }
        drawContent()
    }
}

// ---- Rims, rules and grounds ----------------------------------------------------------------------------

/** The edge of a living surface: a film of colour, the lip of the glaze, or light gathering at the foot. */
internal fun livingRim(t:LivingTones):Brush=when(t.language) {
    DesignLanguage.PEARL->Brush.linearGradient(pearlRim(t).map {it.copy(alpha=if(t.dark).75f else .9f)})
    DesignLanguage.GLAZE->Brush.verticalGradient(listOf(Color.White.copy(alpha=if(t.dark).26f else .95f),glazeBody(t)[2].let {lerp(it,if(t.dark) Color.White else Color.Black,.10f)}))
    else->{val s=skyLight(t);Brush.verticalGradient(0f to lerp(s.zenith,Color.White,if(t.dark).13f else .8f),.6f to s.glow.copy(alpha=.28f),1f to s.line.copy(alpha=.8f))}
}

/** The rule under the header: an iridescent thread, a gold seam with its kinks, or a far horizon. */
internal fun DrawScope.drawLivingHeaderRule(t:LivingTones,alpha:Float) {
    val w=size.width;val h=size.height;val u=1.dp.toPx()
    when(t.language) {
        DesignLanguage.PEARL->{val c=pearlRim(t)
            drawRect(Brush.horizontalGradient(listOf(c[0].copy(alpha=0f))+c.map {it.copy(alpha=alpha)}+c.last().copy(alpha=0f)),Offset(0f,h-1.6f*u),Size(w,1.6f*u))}
        DesignLanguage.GLAZE->{
            val y=h-3f*u
            val seam=Path().apply {
                moveTo(0f,y);lineTo(w*.13f,y-.4f*u);lineTo(w*.17f,y+1.6f*u);lineTo(w*.31f,y+.6f*u);lineTo(w*.56f,y+1.2f*u)
                lineTo(w*.60f,y-1.4f*u);lineTo(w*.64f,y+.4f*u);lineTo(w*.85f,y);lineTo(w*.89f,y+1.5f*u);lineTo(w,y+.7f*u)
            }
            drawPath(seam,goldGlint(seamGold(t),.55f,Offset(0f,y),Offset(w,y)),alpha=alpha,style=Stroke(1.5f*u,join=StrokeJoin.Round))
        }
        DesignLanguage.SKY->if(alpha>0f) {
            val s=skyLight(t).let {it.copy(line=it.line.copy(alpha=alpha))}
            val line=Brush.horizontalGradient(listOf(s.line.copy(alpha=0f),s.line.copy(alpha=.9f*alpha),s.line.copy(alpha=0f)),0f,w)
            drawRect(line,Offset(0f,h-1.2f*u),Size(w,1.2f*u))
        }
        else->Unit
    }
}

/**
 * The page behind living surfaces: colour and gradients only (as every design's ground). The light moves with the pages
 * ([drift], in pages).
 */
internal fun DrawScope.drawLivingGround(t:LivingTones,bg:Color,drift:Float) {
    val w=size.width;val h=size.height;val m=maxOf(w,h)
    fun light(c:Color,alpha:Float,at:Offset,r:Float)=drawCircle(Brush.radialGradient(listOf(c.copy(alpha=alpha),c.copy(alpha=alpha*.4f),Color.Transparent),at,r),r,at)
    when(t.language) {
        DesignLanguage.PEARL->{
            val c=pearlFilm(t.copy(container=bg));val a=if(t.dark).62f else .8f
            light(c[0],a,Offset(w*(.02f-.10f*drift),h*.10f),m*.55f);light(c[2],a,Offset(w*(1.05f-.14f*drift),h*.36f),m*.5f)
            light(c[4],a,Offset(w*(.10f+.12f*drift),h*.72f),m*.5f);light(c[3],a,Offset(w*(.95f-.08f*drift),h*.98f),m*.46f)
        }
        DesignLanguage.GLAZE->{
            // The kiln's warmth from below, daylight from above.
            light(seamGold(t),if(t.dark).10f else .13f,Offset(w*(.85f-.18f*drift),h*1.04f),m*.6f)
            light(t.primary,if(t.dark).09f else .06f,Offset(w*(.05f+.08f*drift),-h*.02f),m*.55f)
        }
        DesignLanguage.SKY->{
            val s=skyLight(t.copy(container=bg))
            drawRect(Brush.verticalGradient(0f to bg,.5f to lerp(bg,s.middle,.75f),.86f to s.low,1f to lerp(s.low,s.glow,if(t.dark).16f else .25f),startY=0f,endY=h))
            val sun=Offset(w*(.78f-.24f*drift),h*1.02f)
            translate(sun.x,sun.y) {withFlat(.42f) {drawCircle(Brush.radialGradient(listOf(s.glow.copy(alpha=if(t.dark).42f else .5f),s.glow.copy(alpha=.12f),Color.Transparent),Offset.Zero,w*.95f),w*.95f,Offset.Zero)}}
        }
        else->Unit
    }
}
