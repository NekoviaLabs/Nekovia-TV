package ru.nekovia.tv;

import android.app.AlertDialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.view.View;
import android.view.Window;
import android.widget.Button;
import android.widget.ListView;

/** Themes app-owned dialogs without replacing Android's input, list or accessibility behavior. */
final class LauncherDialog extends AlertDialog.Builder {
    private final float scale;
    private final java.util.function.Consumer<AlertDialog> tracker;

    LauncherDialog(Context context,float scale){this(context,scale,null);}
    LauncherDialog(Context context,float scale,java.util.function.Consumer<AlertDialog> tracker){
        super(context,R.style.FamilyNetDialogTheme);
        this.tracker=tracker;
        this.scale=Math.max(scale,context.getResources().getDisplayMetrics().density*0.72f);
    }

    static GradientDrawable surface(float scale){
        GradientDrawable shell=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{0xff202938,0xff141a28});
        shell.setCornerRadius(px(scale,20));
        shell.setStroke(px(scale,1),0xff667083);
        return shell;
    }

    private static int px(float s,int n){return Math.max(1,Math.round(s*n));}

    private GradientDrawable buttonBackground(int background,int border){
        GradientDrawable d=new GradientDrawable();
        d.setCornerRadius(px(scale,11));
        d.setColor(background);
        if(border!=Color.TRANSPARENT)d.setStroke(px(scale,2),border);
        return d;
    }

    private StateListDrawable selector(boolean action){
        StateListDrawable list=new StateListDrawable();
        list.addState(new int[]{-android.R.attr.state_enabled},buttonBackground(Color.TRANSPARENT,Color.TRANSPARENT));
        list.addState(new int[]{android.R.attr.state_pressed},buttonBackground(0xff565079,0xfff3e5ff));
        list.addState(new int[]{android.R.attr.state_focused},buttonBackground(0xff33304e,0xfff3e5ff));
        list.addState(new int[]{},buttonBackground(action?0xff263044:Color.TRANSPARENT,Color.TRANSPARENT));
        return list;
    }

    @Override public AlertDialog create(){
        AlertDialog dialog=super.create();
        if(tracker!=null)tracker.accept(dialog);
        dialog.setOnShowListener(ignored->apply(dialog));
        return dialog;
    }

    private void apply(AlertDialog dialog){
        Window w=dialog.getWindow();
        if(w!=null){w.setBackgroundDrawable(surface(scale));w.setDimAmount(.58f);}
        ListView list=dialog.getListView();
        if(list!=null){list.setSelector(selector(false));list.setDividerHeight(0);}
        for(int id:new int[]{AlertDialog.BUTTON_POSITIVE,AlertDialog.BUTTON_NEGATIVE,AlertDialog.BUTTON_NEUTRAL}){
            Button b=dialog.getButton(id);
            if(b==null||b.getVisibility()!=View.VISIBLE)continue;
            int left=b.getPaddingLeft(),top=b.getPaddingTop(),right=b.getPaddingRight(),bottom=b.getPaddingBottom();
            b.setBackground(selector(id==AlertDialog.BUTTON_POSITIVE));
            b.setPadding(left,top,right,bottom);
            b.setAllCaps(false);
            b.setTextColor(new ColorStateList(
                new int[][]{{-android.R.attr.state_enabled},{android.R.attr.state_focused},{}},
                new int[]{0xff8a91a1,0xffffffff,0xffe6dcff}));
        }
    }
}
