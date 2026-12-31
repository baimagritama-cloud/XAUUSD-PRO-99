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
    private final Button send,clear;
    private boolean busy;
    // Reveal only the most recent requested message, after its layout is complete.
    private View pendingReveal;
    private TextView pendingHeadline;
    private boolean pendingBottom;
    private final Consumer<String> onSubmit;
    private final Runnable onClear;
    private final int cyan=0xFF65E6FF,gold=0xFFFFD166;
    MarketChatPanel(Context c,Consumer<String> submit,Runnable close,Runnable resetContext){
        super(c);onSubmit=submit;onClear=resetContext;
        setOrientation(VERTICAL);setPadding(dp(15),dp(13),dp(15),dp(18));
        setBackground(frame(gold,0xFF123043,0xFF050D18));
        setContentDescription("MARKET_CHAT_PANEL");
        LinearLayout title=new LinearLayout(c);title.setGravity(Gravity.CENTER_VERTICAL);title.setOrientation(HORIZONTAL);
        TextView header=label("CHAT ASSISTANT",15,cyan);header.setTypeface(null,Typeface.BOLD);header.setGravity(Gravity.CENTER_VERTICAL);header.setSingleLine(true);
        if(android.os.Build.VERSION.SDK_INT>=26)header.setAutoSizeTextTypeUniformWithConfiguration(9,15,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        header.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        title.addView(header,new LayoutParams(0,dp(34),1));
        clear=button("HAPUS");clear.setTextSize(10);clear.setMinimumWidth(0);clear.setMinWidth(0);clear.setPadding(dp(3),0,dp(3),0);
        clear.setContentDescription("MARKET_CHAT_CLEAR");clear.setOnClickListener(v->confirmClear());
        title.addView(clear,new LayoutParams(dp(66),dp(34)));
        Button x=button("×");x.setContentDescription("MARKET_CHAT_CLOSE");x.setOnClickListener(v->close.run());
        title.addView(x,new LayoutParams(dp(42),dp(34)));addView(title,new LayoutParams(-1,-2));
        scroll=new ScrollView(c);scroll.setFillViewport(false);
        messages=new LinearLayout(c);messages.setOrientation(VERTICAL);messages.setPadding(dp(4),dp(8),dp(4),dp(8));
        scroll.addView(messages,new ScrollView.LayoutParams(-1,-2));addView(scroll,new LayoutParams(-1,0,1));
        addWelcome();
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
        addMessage(true,text);busy=true;send.setEnabled(false);clear.setEnabled(false);
        addMessage(false,"Memeriksa snapshot pasar…");onSubmit.accept(text);
    }
    void answer(String text){
        if(!busy)return;
        if(messages.getChildCount()>0)messages.removeViewAt(messages.getChildCount()-1);
        busy=false;send.setEnabled(true);clear.setEnabled(true);addMessage(false,text);
    }
    private void addWelcome(){
        addMessage(false,"Tanyakan arah, breakout, zona, target harga atau D1 per jam.");
    }
    private void confirmClear(){
        if(busy)return;
        new android.app.AlertDialog.Builder(getContext())
            .setTitle("Hapus percakapan?")
            .setMessage("Hanya pesan chat yang dihapus. Histori candle dan data pasar tetap utuh.")
            .setNegativeButton("BATAL",null)
            .setPositiveButton("HAPUS",(d,w)->{
                if(busy)return;
                messages.removeAllViews();input.setText("");onClear.run();
                addWelcome();
            }).show();
    }
    private void addMessage(boolean own,String text){
        while(messages.getChildCount()>=24)messages.removeViewAt(0);
        TextView bubble=label(text,13,0xFFEAF2FF);bubble.setTextIsSelectable(true);
        String summary=own?text:MarketChatPresentation.compact(text);
        boolean expandable=!own&&!text.equals(summary);
        if(!own)bubble.setText(styledAnswer(summary,false));
        bubble.setLineSpacing(dp(3),1.05f);
        bubble.setPadding(dp(14),dp(12),dp(14),dp(14));
        // The outer chassis keeps its gold bevel; a dark inset lets every answer color remain legible.
        GradientDrawable inset=new GradientDrawable();inset.setColor(own?0xFF143448:0xFF0C1927);
        inset.setCornerRadius(dp(7));inset.setStroke(dp(1),own?cyan:0xFF8D783B);bubble.setBackground(inset);
        bubble.setTag(own?"MARKET_CHAT_QUESTION":"MARKET_CHAT_ANSWER");bubble.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        LayoutParams p=new LayoutParams(own?-2:-1,-2);p.setMargins(own?dp(18):0,dp(5),own?0:dp(5),dp(5));
        p.gravity=own?Gravity.END:Gravity.START;
        LinearLayout group=new LinearLayout(getContext());group.setOrientation(VERTICAL);
        if(expandable){
            Button details=button("LIHAT DETAIL");details.setTextSize(11);details.setContentDescription("MARKET_CHAT_DETAIL");
            details.setPadding(dp(10),0,dp(10),0);
            LayoutParams detailParams=new LayoutParams(dp(132),dp(34));detailParams.gravity=Gravity.END;detailParams.bottomMargin=dp(3);
            group.addView(details,detailParams);
            final boolean[] expanded={false};
            details.setOnClickListener(v->{
                expanded[0]=!expanded[0];
                bubble.setText(styledAnswer(expanded[0]?text:summary,expanded[0]));
                details.setText(expanded[0]?"RINGKAS":"LIHAT DETAIL");
                revealAfterLayout(group,bubble,false);
            });
        }
        group.addView(bubble,new LayoutParams(own?-2:-1,-2));
        messages.addView(group,p);
        // A posted smooth scroll can run before this new group has its final top,
        // or race the previous pending-message fullScroll and focus reveal.
        // Place the current headline after layout, without changing focus.
        revealAfterLayout(group,bubble,own||busy);
    }
    private void revealAfterLayout(View group,TextView headline,boolean bottom){
        pendingReveal=group;pendingHeadline=headline;pendingBottom=bottom;
        // A new answer or expanded report may resize the content; request a fresh layout
        // even when a previous scroll was already queued. No stale scroll callbacks.
        requestLayout();
    }
    @Override protected void onLayout(boolean changed,int left,int top,int right,int bottom){
        super.onLayout(changed,left,top,right,bottom);
        View group=pendingReveal;TextView headline=pendingHeadline;
        if(group==null||group.getParent()!=messages||scroll.getHeight()<=0||group.getHeight()<=0)return;
        boolean toBottom=pendingBottom;
        pendingReveal=null;pendingHeadline=null;
        // scrollTo clamps to the content height; for a short last answer the
        // top may be above the maximum offset, but the headline remains visible.
        scroll.scrollTo(0,toBottom?messages.getHeight():group.getTop());
        if(!toBottom&&headline!=null){
            android.graphics.Rect visible=new android.graphics.Rect();
            boolean shown=headline.getLocalVisibleRect(visible);
            int firstLineBottom=headline.getCompoundPaddingTop()+
                (headline.getLayout()==null?0:headline.getLayout().getLineBottom(0));
            boolean startVisible=shown&&visible.top<=headline.getCompoundPaddingTop()&&visible.bottom>=firstLineBottom;
            String text=headline.getText().toString();
            String kind=text.startsWith("XAUUSD • SNAPSHOT")?"LIVE":text.startsWith("DATA LIVE")?"WITHHELD":"OTHER";
            android.util.Log.i("MarketChatAudit","MARKET_CHAT_HEADLINE_LAYOUT kind="+kind+" visible="+startVisible+" top="+group.getTop()+" scroll="+scroll.getScrollY());
        }
    }
    private static final java.util.regex.Pattern KEY=java.util.regex.Pattern.compile(
        "(?i)\\b(?:NAIK|TURUN|BULLISH|BEARISH|MIXED|SIDWAY|SIDEWAYS|SUDAH TERSENTUH|BELUM TERSENTUH|Prob|Waktu breakout|Waktu sentuhan target)\\b|\\b\\d{2}:\\d{2}(?::\\d{2})?\\b|\\b\\d+\\s*[-–—]\\s*\\d+\\s*(?:candle|menit|jam|hari)\\b|(?<![\\w.])\\d+(?:[.,]\\d+|%)(?![\\w.])");
    private static final java.util.regex.Pattern DIRECTION=java.util.regex.Pattern.compile(
        "(?i)(?<![A-Z])(?:BULLISH|BEARISH|MIXED|SIDEWAYS?|SIDWAY)(?![A-Z])");
    static CharSequence styledAnswer(String answer){return styledAnswer(answer,true);}
    static CharSequence styledAnswer(String answer,boolean headings){
        SpannableStringBuilder out=new SpannableStringBuilder();
        for(MarketChatPresentation.Paragraph part:MarketChatPresentation.paragraphs(answer)){
            if(out.length()>0)out.append("\n\n");
            int start=out.length();
            if(headings&&!part.title.isEmpty()){
                out.append(part.title).append('\n');
                out.setSpan(new StyleSpan(Typeface.BOLD),start,out.length()-1,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            int body=out.length();
            out.append(part.text);
            int end=out.length();
            out.setSpan(new ForegroundColorSpan(part.color),start,end,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE|(1<<Spanned.SPAN_PRIORITY_SHIFT));
            // Bold the first descriptive line; leave numerical detail and evidence readable.
            int newline=part.text.indexOf("\n");
            int firstEnd=newline<0?end:body+newline;
            if(firstEnd>body)out.setSpan(new StyleSpan(Typeface.BOLD),body,firstEnd,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            // Emphasize exact prices, empirical probabilities and key labels in both modes.
            java.util.regex.Matcher key=KEY.matcher(part.text);
            while(key.find())out.setSpan(new StyleSpan(Typeface.BOLD),body+key.start(),body+key.end(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            java.util.regex.Matcher direction=DIRECTION.matcher(part.text);
            while(direction.find()){
                String word=direction.group().toUpperCase(java.util.Locale.ROOT);
                int color="BULLISH".equals(word)?MarketChatPresentation.Tone.BULL.color:
                    "BEARISH".equals(word)?MarketChatPresentation.Tone.BEAR.color:MarketChatPresentation.Tone.PREDICTION.color;
                int a=body+direction.start(),b=body+direction.end();
                out.setSpan(new ForegroundColorSpan(color),a,b,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                out.setSpan(new StyleSpan(Typeface.BOLD),a,b,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
        return out;
    }
    private TextView label(String text,int sp,int color){TextView t=new TextView(getContext());t.setText(text);t.setTextColor(color);t.setTextSize(sp);t.setGravity(Gravity.START);return t;}
    private Button button(String text){Button b=new Button(getContext());b.setText(text);b.setAllCaps(false);b.setTextSize(12);b.setTextColor(0xFFEAF2FF);b.setMinHeight(0);b.setMinimumHeight(0);b.setBackground(frame(cyan,0xFF174459,0xFF091522));return b;}
    private RoboticFrameDrawable frame(int edge,int top,int bottom){return new RoboticFrameDrawable(getResources().getDisplayMetrics().density,edge,top,bottom);}
    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
}
