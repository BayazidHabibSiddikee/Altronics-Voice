package com.altronics.simulator;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LightingColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.View;
import java.io.IOException;
import java.io.InputStream;

/** Kaia Face art, drawn locally without a browser or script runtime. */
final class RobotFace extends View {
    private static final PreviewState.Gesture IDLE=PreviewState.Gesture.IDLE;
    private static final String[] NAMES={"default","happy","sad","thinking"};
    private static final PreviewState.Gesture[] STATES={
        IDLE, PreviewState.Gesture.HAPPY, PreviewState.Gesture.SAD, PreviewState.Gesture.THINK};
    private static final int[] TINTS={0xff8af7e7,0xffa2ffd3,0xffa7c7ff,0xffffd286};
    private static final float[][] PIVOT={{.5f,.5f},{.5f,.5f},{.5f,.5f},{.5f,364f/488}};
    private final Bitmap[][] sprites=new Bitmap[4][2];
    private final LightingColorFilter[] filters=new LightingColorFilter[4];
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final RectF visor=new RectF(), bezel=new RectF(), eye=new RectF();
    private final Path clip=new Path();
    private RadialGradient shade;
    private PreviewState.Gesture current=IDLE, previous=IDLE;
    private long changed=SystemClock.uptimeMillis(), started=changed;
    private boolean foreground;
    RobotFace(Context context) {
        super(context);
        for(int i=0;i<STATES.length;i++){
            filters[i]=new LightingColorFilter(TINTS[i],0);
            for(int side=0;side<2;side++){
                String file="face/"+NAMES[i]+(side==0?"-left.png":"-right.png");
                try(InputStream input=context.getAssets().open(file)) {
                    sprites[i][side]=BitmapFactory.decodeStream(input);
                } catch(IOException ignored) { /* Rounded native fallback remains available. */ }
            }
        }
    }
    void setGesture(PreviewState.Gesture next) {
        if(next==current) return;
        previous=current;
        current=next;
        changed=SystemClock.uptimeMillis();
        invalidate();
    }
    void reset(){
        previous=current=IDLE;
        changed=started=SystemClock.uptimeMillis();
        invalidate();
    }
    void setForeground(boolean active){
        foreground=active;
        if(active) started=SystemClock.uptimeMillis();
        invalidate();
    }
    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH){
        float pad=Math.min(w,h)*.05f;
        bezel.set(pad,pad,w-pad,h-pad);
        visor.set(pad*1.55f,pad*1.6f,w-pad*1.55f,h-pad*1.6f);
        float radius=Math.min(visor.height()*.23f,visor.width()*.18f);
        clip.reset();
        clip.addRoundRect(visor,radius,radius,Path.Direction.CW);
        shade=new RadialGradient(w*.5f,h*.42f,Math.max(1f,w*.54f),
            new int[]{0xff173941,0xff0a191f,0xff070f18},new float[]{0,.55f,1f},Shader.TileMode.CLAMP);
    }
    private static int index(PreviewState.Gesture state){
        return switch(state){case HAPPY->1;case SAD->2;case THINK->3;default->0;};
    }
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);
        if(visor.isEmpty())return;
        final long now=SystemClock.uptimeMillis();
        final long age=now-changed;
        boolean animate=foreground && ValueAnimator.areAnimatorsEnabled();
        float w=visor.width(),h=visor.height(),rad=Math.min(w*.18f,h*.23f);
        paint.setShader(null);paint.setColor(0xff233b48);paint.setAlpha(255);
        c.drawRoundRect(bezel,rad+3,rad+3,paint);
        paint.setShader(shade);c.drawRoundRect(visor,rad,rad,paint);paint.setShader(null);
        c.save();c.clipPath(clip);
        float blend=previous==current?1f:FaceMotion.blend(age,animate);
        float blink=FaceMotion.blink(now-started,animate);
        if(blend<1f) drawPose(c,previous,1f-blend,blink,age,animate);
        drawPose(c,current,blend,blink,age,animate);
        paint.setColor(TINTS[index(current)]);paint.setAlpha(165);
        float lamp=Math.max(2f,h*.016f),y=visor.top+h*.81f,cx=visor.centerX();
        c.drawRoundRect(cx-h*.06f,y-lamp,cx+h*.06f,y+lamp,lamp,lamp,paint);
        c.restore();
        if(animate && isShown()) postInvalidateDelayed(33);
    }
    private void drawPose(Canvas c,PreviewState.Gesture pose,float opacity,float blink,long age,boolean animate){
        int i=index(pose);
        float w=visor.width(),h=visor.height();
        float gaze=FaceMotion.gazeX(pose,age,animate)*w*.09f;
        float eyeY=visor.top+h*.44f+h*.085f*FaceMotion.gazeY(pose)
            +h*.07f*FaceMotion.bounce(pose,age,animate);
        float scale=Math.min(w,h*2.05f)/1040f;
        if(pose==IDLE)scale*=1.38f;
        if(pose==PreviewState.Gesture.THINK)scale=Math.min(scale,h*.34f/364f);
        for(int side=0;side<2;side++){
            float cx=visor.centerX()+w*(side==0?-.245f:.245f)+gaze;
            Bitmap b=sprites[i][side];
            float halfW=b==null?h*.06f:b.getWidth()*scale*.5f;
            float fullH=b==null?h*.24f:b.getHeight()*scale;
            float pivot=PIVOT[i][side];
            float top=eyeY-fullH*pivot*blink,bottom=eyeY+fullH*(1-pivot)*blink;
            eye.set(cx-halfW,top,cx+halfW,bottom);
            paint.setColor(TINTS[i]);
            paint.setAlpha(Math.round(255*opacity));
            if(b!=null && pose!=IDLE){
                paint.setColorFilter(filters[i]);
                c.drawBitmap(b,null,eye,paint);
                paint.setColorFilter(null);
            }else{
                float round=Math.min(halfW*.53f,(bottom-top)*.5f);
                c.drawRoundRect(eye,round,round,paint);
            }
        }
    }
}
