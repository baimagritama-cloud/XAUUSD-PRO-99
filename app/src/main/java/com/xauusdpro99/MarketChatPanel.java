package com.xauusdpro99;

import android.content.Context;
import android.graphics.Typeface;
import android.text.InputFilter;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.*;
import java.util.function.Consumer;

/** Bounded native chat UI. Computation/market ownership are supplied by MainActivity. */
final class MarketChatPanel extends LinearLayout {
    private final LinearLayout messages;
    private final ScrollView scroll;
    private final EditText input;
    private final Button send;
    private boolean busy;
    private final Consumer<String> onSubmit;
    private final int cyan=0xFF65E6FF,gold=0xFFFFD166;
    MarketChatPanel(Context c,Consumer<String> submit,Runnable close){
        super(c);onSubmit=submit;
        setOrientation(VERTICAL);setPadding(dp(15),dp(13),dp(15),dp(18));
        setBackground(frame(gold,0xFF123043,0xFF050D18));
        setContentDescription("MARKET_CHAT_PANEL");
        LinearLayout title=new LinearLayout(c);title.setGravity(Gravity.CENTER_VERTICAL);title.setOrientation(HORIZONTAL);
        TextView header=label("CHAT ASSISTANT",15,cyan);header.setTypeface(null,Typeface.BOLD);header.setGravity(Gravity.CENTER_VERTICAL);header.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        title.addView(header,new LayoutParams(0,dp(34),1));
        Button x=button("×");x.setContentDescription("MARKET_CHAT_CLOSE");x.setOnClickListener(v->close.run());
        title.addView(x,new LayoutParams(dp(42),dp(34)));addView(title,new LayoutParams(-1,-2));
        scroll=new ScrollView(c);scroll.setFillViewport(false);
        messages=new LinearLayout(c);messages.setOrientation(VERTICAL);messages.setPadding(dp(4),dp(8),dp(4),dp(8));
        scroll.addView(messages,new ScrollView.LayoutParams(-1,-2));addView(scroll,new LayoutParams(-1,0,1));
        addMessage(false,"Tanyakan analisis XAUUSD, arah tren, breakout, zona, target harga atau prediksi D1 per jam. Jawaban berdasarkan data yang tervalidasi.");
        LinearLayout chips=new LinearLayout(c);chips.setOrientation(HORIZONTAL);
        for(String prompt:new String[]{"Analisis M15","Posisi zona","D1 per jam"}){
            Button b=button(prompt);b.setTextSize(10);b.setMinWidth(0);b.setMinimumWidth(0);b.setPadding(dp(2),0,dp(2),0);
            b.setOnClickListener(v->{if(!busy)submit(prompt);});
            chips.addView(b,new LayoutParams(0,dp(32),1));
        }
        addView(chips,new LayoutParams(-1,-2));
        LinearLayout entry=new LinearLayout(c);entry.setOrientation(HORIZONTAL);entry.setGravity(Gravity.CENTER_VERTICAL);
        input=new EditText(c);input.setHint("Ketik pertanyaan...");input.setHintTextColor(0xFFB6C7D7);
        input.setTextColor(0xFFEAF2FF);input.setTextSize(13);input.setSingleLine(true);input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(400)});
        input.setImeOptions(EditorInfo.IME_ACTION_SEND);input.setContentDescription("MARKET_CHAT_INPUT");
        input.setPadding(dp(13),dp(5),dp(13),dp(5));input.setBackground(frame(cyan,0xFF21394B,0xFF091723));
        entry.addView(input,new LayoutParams(0,dp(42),1));
        send=button("KIRIM");send.setContentDescription("MARKET_CHAT_SEND");send.setOnClickListener(v->submit(input.getText().toString()));
        entry.addView(send,new LayoutParams(dp(62),dp(42)));
        addView(entry,new LayoutParams(-1,-2));
        input.setOnEditorActionListener((v,a,e)->{if(a==EditorInfo.IME_ACTION_SEND){submit(input.getText().toString());return true;}return false;});
        setFocusableInTouchMode(true);requestFocus();
    }
    private void submit(String question){
        if(busy||question==null||question.trim().isEmpty())return;
        String text=question.trim();input.setText("");
        android.view.inputmethod.InputMethodManager imm=(android.view.inputmethod.InputMethodManager)getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
        if(imm!=null)imm.hideSoftInputFromWindow(input.getWindowToken(),0);
        input.clearFocus();requestFocus();
        addMessage(true,text);busy=true;send.setEnabled(false);
        addMessage(false,"Memeriksa snapshot pasar…");onSubmit.accept(text);
    }
    void answer(String text){
        if(!busy)return;
        if(messages.getChildCount()>0)messages.removeViewAt(messages.getChildCount()-1);
        busy=false;send.setEnabled(true);addMessage(false,text);
    }
    private void addMessage(boolean own,String text){
        while(messages.getChildCount()>=24)messages.removeViewAt(0);
        TextView bubble=label(text,13,0xFFEAF2FF);bubble.setTextIsSelectable(true);
        if(!own)bubble.setText(styledAnswer(text));
        bubble.setLineSpacing(dp(3),1.05f);
        bubble.setPadding(dp(14),dp(12),dp(14),dp(14));
        // The outer chassis keeps its gold bevel; a dark inset lets every answer color remain legible.
        GradientDrawable inset=new GradientDrawable();inset.setColor(own?0xFF143448:0xFF0C1927);
        inset.setCornerRadius(dp(7));inset.setStroke(dp(1),own?cyan:0xFF8D783B);bubble.setBackground(inset);
        bubble.setTag(own?"MARKET_CHAT_QUESTION":"MARKET_CHAT_ANSWER");bubble.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        LayoutParams p=new LayoutParams(-1,-2);p.setMargins(own?dp(18):0,dp(5),own?0:dp(5),dp(5));
        p.gravity=own?Gravity.END:Gravity.START;messages.addView(bubble,p);
        // Scroll to the start of a long answer: preserve access to its headline instead of jumping to the last line.
        scroll.post(()->{if(own||busy)scroll.fullScroll(View.FOCUS_DOWN);else scroll.smoothScrollTo(0,bubble.getTop());});
    }
    static CharSequence styledAnswer(String answer){
        SpannableStringBuilder out=new SpannableStringBuilder();
        for(MarketChatPresentation.Paragraph part:MarketChatPresentation.paragraphs(answer)){
            if(out.length()>0)out.append("\n\n");
            int start=out.length();
            if(!part.title.isEmpty()){
                out.append(part.title).append('\n');
                out.setSpan(new StyleSpan(Typeface.BOLD),start,out.length()-1,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            int body=out.length();
            out.append(part.text);
            int end=out.length();
            out.setSpan(new ForegroundColorSpan(part.color),start,end,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            // Bold the first descriptive line; leave numerical detail and evidence readable.
            int newline=part.text.indexOf("\n");
            int firstEnd=newline<0?end:body+newline;
            if(firstEnd>body)out.setSpan(new StyleSpan(Typeface.BOLD),body,firstEnd,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return out;
    }
    private TextView label(String text,int sp,int color){TextView t=new TextView(getContext());t.setText(text);t.setTextColor(color);t.setTextSize(sp);t.setGravity(Gravity.START);return t;}
    private Button button(String text){Button b=new Button(getContext());b.setText(text);b.setAllCaps(false);b.setTextSize(12);b.setTextColor(0xFFEAF2FF);b.setMinHeight(0);b.setMinimumHeight(0);b.setBackground(frame(cyan,0xFF174459,0xFF091522));return b;}
    private RoboticFrameDrawable frame(int edge,int top,int bottom){return new RoboticFrameDrawable(getResources().getDisplayMetrics().density,edge,top,bottom);}
    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
}
