// SPDX-License-Identifier: AGPL-3.0-only
package ch.kellerklar.local;

import android.content.Context;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ScrollView;

/** A real scrollable, zoomable layout, including transformed hit targets.
 * A pinch cancels the child press so no bottle can be accidentally selected. */
final class RackZoomViewport extends FrameLayout {
    static final float MAX=RackZoomMath.MAX;
    static final class Position {
        final float zoom;
        final int x,y;
        Position(float zoom,int x,int y){this.zoom=zoom;this.x=x;this.y=y;}
    }
    interface ZoomListener {void changed(float level);}
    private final ScrollView vertical;
    private final HorizontalScrollView horizontal;
    private final ScaledContent scaled;
    private final ScaleGestureDetector detector;
    private float zoom=1f;
    private boolean pinching;
    private int pendingX=-1,pendingY=-1;
    private ZoomListener listener;

    RackZoomViewport(Context context,View content) {
        super(context);
        vertical=new ScrollView(context);
        horizontal=new HorizontalScrollView(context);
        scaled=new ScaledContent(context,content);
        horizontal.addView(scaled,new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,ViewGroup.LayoutParams.WRAP_CONTENT));
        vertical.addView(horizontal,new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT));
        addView(vertical,new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.MATCH_PARENT));
        detector=new ScaleGestureDetector(context,new ScaleGestureDetector.SimpleOnScaleGestureListener(){
            @Override public boolean onScale(ScaleGestureDetector d){
                zoomAt(zoom*d.getScaleFactor(),d.getFocusX(),d.getFocusY());
                return true;
            }
        });
        detector.setQuickScaleEnabled(false);
    }
    void setZoomListener(ZoomListener listener){this.listener=listener;listener.changed(zoom);}
    void step(float multiplier){zoomAt(zoom*multiplier,getWidth()/2f,getHeight()/2f);}
    void fit(){
        int w=scaled.content.getMeasuredWidth(),h=scaled.content.getMeasuredHeight();
        if(w<=0||h<=0||getWidth()<=0||getHeight()<=0)return;
        zoom=RackZoomMath.fit(getWidth(),getHeight(),w,h);
        pendingX=0;pendingY=0;scaled.requestLayout();applyScrollLater();notifyZoom();
    }
    void reset(){zoom=1f;pendingX=0;pendingY=0;scaled.requestLayout();applyScrollLater();notifyZoom();}
    Position position(){return new Position(zoom,pendingX>=0?pendingX:horizontal.getScrollX(),pendingY>=0?pendingY:vertical.getScrollY());}
    void restore(Position p){
        if(p==null)return;
        zoom=Float.isFinite(p.zoom)&&p.zoom>0?Math.min(MAX,p.zoom):1f;pendingX=Math.max(0,p.x);pendingY=Math.max(0,p.y);
        scaled.requestLayout();applyScrollLater();notifyZoom();
    }
    /** Center the exact compartment, using its unscaled coordinates. */
    void reveal(View target,float level){
        if(target==null)return;
        Runnable center=()->{
            View child=target;float x=target.getWidth()/2f,y=target.getHeight()/2f;
            while(child!=scaled.content){
                x+=child.getLeft();y+=child.getTop();
                if(!(child.getParent() instanceof View))return;
                child=(View)child.getParent();
            }
            zoom=clamp(level);
            pendingX=Math.max(0,Math.round(x*zoom-getWidth()/2f));
            pendingY=Math.max(0,Math.round(y*zoom-getHeight()/2f));
            scaled.requestLayout();applyScrollLater();notifyZoom();
        };
        if(getWidth()>0&&target.getWidth()>0){post(center);return;}
        getViewTreeObserver().addOnGlobalLayoutListener(new android.view.ViewTreeObserver.OnGlobalLayoutListener(){
            @Override public void onGlobalLayout(){
                if(getWidth()==0||target.getWidth()==0)return;
                getViewTreeObserver().removeOnGlobalLayoutListener(this);post(center);
            }
        });
    }
    @Override public boolean dispatchTouchEvent(MotionEvent event){
        int action=event.getActionMasked();
        if(action==MotionEvent.ACTION_DOWN)pinching=false;
        if(action==MotionEvent.ACTION_POINTER_DOWN&&!pinching){
            MotionEvent cancel=MotionEvent.obtain(event);cancel.setAction(MotionEvent.ACTION_CANCEL);
            super.dispatchTouchEvent(cancel);cancel.recycle();
            pinching=true;
            if(getParent()!=null)getParent().requestDisallowInterceptTouchEvent(true);
        }
        detector.onTouchEvent(event);
        if(pinching){
            if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL){
                pinching=false;
                if(getParent()!=null)getParent().requestDisallowInterceptTouchEvent(false);
            }
            return true;
        }
        return super.dispatchTouchEvent(event);
    }
    float minimumZoom(){return RackZoomMath.minimum(getWidth(),getHeight(),scaled.content.getMeasuredWidth(),scaled.content.getMeasuredHeight());}
    private float clamp(float value){return Math.max(minimumZoom(),Math.min(MAX,value));}
    private void zoomAt(float requested,float focusX,float focusY){
        if(!Float.isFinite(requested))return;
        float next=clamp(requested);
        if(Math.abs(next-zoom)<.001f)return;
        float ratio=next/zoom;
        int x=pendingX>=0?pendingX:horizontal.getScrollX();
        int y=pendingY>=0?pendingY:vertical.getScrollY();
        pendingX=Math.max(0,Math.round((x+focusX)*ratio-focusX));
        pendingY=Math.max(0,Math.round((y+focusY)*ratio-focusY));
        zoom=next;scaled.requestLayout();notifyZoom();
    }
    private void notifyZoom(){if(listener!=null)listener.changed(zoom);}
    private void applyScrollLater(){
        post(()->{
            // Layout may still be pending when called from restore/reset; onLayout
            // schedules a second application after the new scaled size is known.
            if(scaled.isLayoutRequested())return;
            if(pendingX>=0){horizontal.scrollTo(pendingX,0);pendingX=-1;}
            if(pendingY>=0){vertical.scrollTo(0,pendingY);pendingY=-1;}
        });
    }
    private final class ScaledContent extends ViewGroup {
        private final View content;
        ScaledContent(Context context,View content){
            super(context);this.content=content;setClipChildren(false);setClipToPadding(false);addView(content);
            content.setPivotX(0);content.setPivotY(0);
        }
        @Override protected void onMeasure(int ws,int hs){
            content.measure(MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED),MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED));
            setMeasuredDimension(Math.max(1,Math.round(content.getMeasuredWidth()*zoom)),Math.max(1,Math.round(content.getMeasuredHeight()*zoom)));
        }
        @Override protected void onLayout(boolean changed,int l,int t,int r,int b){
            content.layout(0,0,content.getMeasuredWidth(),content.getMeasuredHeight());
            content.setScaleX(zoom);content.setScaleY(zoom);applyScrollLater();
        }
    }
}
