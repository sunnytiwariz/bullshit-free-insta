package dev.still.instafocus;

import android.app.*;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.*;
import android.text.*;
import android.view.*;
import android.view.inputmethod.*;
import android.webkit.*;
import android.widget.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import org.json.JSONObject;

/** A single, persistent Instagram WebView. No password fields, browser chrome or JavaScript bridge. */
public final class MainActivity extends Activity {
    private static final int HOME=0, FIND=1, CHAT=2, PROFILE=3;
    private static final int MATCH=-1, WRAP=-2;
    private static final String[] LABELS={"Home","Search","Chats","Profile"};
    private static final int[] ICONS={R.drawable.home,R.drawable.search,R.drawable.chat,R.drawable.person};
    private LinearLayout shell, nav;
    private FrameLayout stage, curtain;
    private WebView web;
    private TextView status;
    private Button retry;
    private ProgressBar busy;
    private final TextView[] tabs=new TextView[4];
    private int selected=HOME, generation=0;
    private boolean wide, failed, keyboard, waitingForSearch, requestedFollowing, shortLink;
    private String script, lastPath="", reelAccess, thread=Routes.DM;
    private ValueCallback<Uri[]> upload;
    private static final int MEDIA=26;

    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private int color(int resource){return getColor(resource);}
    private GradientDrawable pill(int c,int r) {
        GradientDrawable bg=new GradientDrawable();
        bg.setColor(c);bg.setCornerRadius(dp(r));
        return bg;
    }
    private LinearLayout.LayoutParams size(int w,int h){return new LinearLayout.LayoutParams(w,h);}
    private TextView label(String copy,int sp,int ink){
        TextView v=new TextView(this);
        v.setText(copy);v.setTextSize(sp);v.setTextColor(color(ink));
        v.setGravity(Gravity.CENTER);return v;
    }
    private View.OnClickListener action(final int n){
        return new View.OnClickListener(){public void onClick(View view){select(n);}};
    }
    private void mark(int n) {
        selected=n;
        for(int j=0;j<tabs.length;j++){
            TextView t=tabs[j]; if(t==null) continue;
            boolean active=j==n;
            int tone=color(active?R.color.pine:R.color.muted);
            t.setSelected(active);t.setTextColor(tone);
            t.setTypeface(Typeface.create(active?"sans-serif-medium":"sans-serif",Typeface.NORMAL));
            Drawable icon=getDrawable(ICONS[j]).mutate();icon.setTint(tone);
            t.setCompoundDrawablesWithIntrinsicBounds(null,icon,null,null);
            t.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x280D8960),
                    pill(active?color(R.color.active):Color.TRANSPARENT,19),pill(Color.WHITE,19)));
        }
    }
    private void layoutTabs(boolean rail){
        wide=rail;
        shell.setOrientation(rail?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
        shell.removeView(nav);
        nav.removeAllViews();
        nav.setGravity(Gravity.CENTER);nav.setBackgroundColor(color(R.color.paper));
        nav.setOrientation(rail?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL);
        nav.setPadding(dp(5),dp(5),dp(5),dp(5));
        if(rail) shell.addView(nav,0,size(dp(88),MATCH)); else shell.addView(nav,size(MATCH,dp(68)));
        stage.setLayoutParams(new LinearLayout.LayoutParams(rail?0:MATCH,rail?MATCH:0,1f));
        for(int n=0;n<4;n++){
            TextView t=tabs[n]=label(LABELS[n],12,R.color.muted);
            t.setSingleLine(true);t.setCompoundDrawablePadding(dp(2));
            t.setOnClickListener(action(n));t.setFocusable(true);
            t.setTooltipText(n==HOME?"Following":n==FIND?"Profiles only":n==CHAT?"Direct messages":"Your profile");
            LinearLayout.LayoutParams p=rail?size(MATCH,dp(60)):new LinearLayout.LayoutParams(0,MATCH,1f);
            p.setMargins(dp(2),dp(2),dp(2),dp(2));nav.addView(t,p);
        }
        tabs[HOME].setOnLongClickListener(new View.OnLongClickListener(){
            public boolean onLongClick(View v){options();return true;}
        });
        mark(selected);
        nav.setVisibility(keyboard&&!rail?View.GONE:View.VISIBLE);
    }
    private boolean useRail(int w,int h){
        float d=getResources().getDisplayMetrics().density;
        return Routes.useRail(w/d,h/d);
    }
    private void buildShell(){
        shell=new LinearLayout(this);
        shell.setBackgroundColor(color(R.color.paper));
        nav=new LinearLayout(this);
        stage=new FrameLayout(this);shell.addView(stage);
        web=new WebView(this);
        web.setBackgroundColor(color(R.color.paper));
        web.setOverScrollMode(View.OVER_SCROLL_NEVER);
        // The native layer also cancels drags for an open, DM-granted clip.
        // Ordinary taps, the chat list and the profile grids keep their gestures.
        web.setOnTouchListener(new View.OnTouchListener(){
            private float downX,downY;
            private boolean cancelled;
            @Override public boolean onTouch(View v,MotionEvent e){
                if(reelAccess==null)return false;
                int action=e.getActionMasked();
                if(action==MotionEvent.ACTION_DOWN){
                    downX=e.getX();downY=e.getY();cancelled=false;
                }else if(action==MotionEvent.ACTION_MOVE&&!cancelled&&
                        (Math.abs(e.getY()-downY)>dp(10)||Math.abs(e.getX()-downX)>dp(10))){
                    MotionEvent cancel=MotionEvent.obtain(e);
                    cancel.setAction(MotionEvent.ACTION_CANCEL);v.onTouchEvent(cancel);cancel.recycle();cancelled=true;
                }
                return cancelled;
            }
        });
        stage.addView(web,new FrameLayout.LayoutParams(MATCH,MATCH));
        curtain=new FrameLayout(this);
        curtain.setBackgroundColor(color(R.color.paper));curtain.setClickable(true);
        LinearLayout message=new LinearLayout(this);
        message.setGravity(Gravity.CENTER);message.setOrientation(LinearLayout.VERTICAL);
        message.setPadding(dp(24),0,dp(24),0);
        busy=new ProgressBar(this);message.addView(busy,size(dp(30),dp(30)));
        status=label("",16,R.color.ink);status.setPadding(0,dp(16),0,dp(16));
        message.addView(status,size(MATCH,WRAP));
        retry=new Button(this);retry.setAllCaps(false);retry.setText("Try again");
        retry.setTextColor(color(R.color.paper));retry.setBackground(pill(color(R.color.pine),18));
        retry.setOnClickListener(new View.OnClickListener(){public void onClick(View v){
            if(Routes.path(web.getUrl())!=null&&!Routes.reelRoute(Routes.path(web.getUrl()))){loading();web.reload();}
            else open(Routes.HOME);
        }});
        message.addView(retry,size(dp(160),dp(50)));
        curtain.addView(message,new FrameLayout.LayoutParams(MATCH,WRAP,Gravity.CENTER));
        stage.addView(curtain,new FrameLayout.LayoutParams(MATCH,MATCH));
        Configuration c=getResources().getConfiguration();
        layoutTabs(useRail(dp(c.screenWidthDp),dp(c.screenHeightDp)));
        shell.addOnLayoutChangeListener(new View.OnLayoutChangeListener(){
            @Override public void onLayoutChange(View v,int l,int t,int r,int b,int ol,int ot,int or,int ob){
                int w=r-l-v.getPaddingLeft()-v.getPaddingRight();
                int h=b-t-v.getPaddingTop()-v.getPaddingBottom();
                if(w>0&&h>0&&!keyboard&&wide!=useRail(w,h))layoutTabs(!wide);
            }
        });
        if(Build.VERSION.SDK_INT>=30) installInsets(); else shell.setFitsSystemWindows(true);
        setContentView(shell);loading();
    }
    @android.annotation.TargetApi(30)
    private void installInsets(){
        getWindow().setDecorFitsSystemWindows(false);
        shell.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener(){
            @Override public WindowInsets onApplyWindowInsets(View v,WindowInsets window){
                keyboard=window.isVisible(WindowInsets.Type.ime());
                Insets s=window.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
                v.setPadding(s.left,s.top,s.right,s.bottom);
                nav.setVisibility(keyboard&&!wide?View.GONE:View.VISIBLE);
                return WindowInsets.CONSUMED;
            }
        });
    }

    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        try(InputStream in=getAssets().open("focus.js");ByteArrayOutputStream data=new ByteArrayOutputStream()){
            byte[] tmp=new byte[4096]; int n;
            while((n=in.read(tmp))!=-1)data.write(tmp,0,n);
            script=new String(data.toByteArray(),StandardCharsets.UTF_8);
        }catch(IOException missing){finish();return;}
        buildShell();
        WebSettings s=web.getSettings();
        s.setJavaScriptEnabled(true);s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false);s.setAllowContentAccess(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        s.setSafeBrowsingEnabled(true);s.setSupportMultipleWindows(false);
        s.setJavaScriptCanOpenWindowsAutomatically(false);
        s.setMediaPlaybackRequiresUserGesture(true);
        s.setUseWideViewPort(true);s.setLoadWithOverviewMode(false);
        s.setTextZoom(100);s.setSupportZoom(true);s.setBuiltInZoomControls(true);s.setDisplayZoomControls(false);
        CookieManager jar=CookieManager.getInstance();
        jar.setAcceptCookie(true);jar.setAcceptThirdPartyCookies(web,false);
        web.setWebViewClient(new Client());
        web.setWebChromeClient(new Chrome());
        // Use Instagram's real login and its cookies. Never request or store a password here.
        open(getPreferences(MODE_PRIVATE).getBoolean("opened",false)?Routes.HOME:Routes.LOGIN);
    }
    private void loading(){
        failed=false;generation++;
        curtain.setVisibility(View.VISIBLE);retry.setVisibility(View.GONE);
        busy.setVisibility(View.VISIBLE);status.setText("");
    }
    private void error(String msg){
        failed=true;generation++;busy.setVisibility(View.GONE);
        status.setText(msg);retry.setVisibility(View.VISIBLE);curtain.setVisibility(View.VISIBLE);
    }
    private void toast(String msg){Toast.makeText(this,msg,Toast.LENGTH_SHORT).show();}
    private void open(String url){
        if(Routes.path(url)==null)return;
        if(Routes.HOME.equals(url))requestedFollowing=true;
        loading();web.loadUrl(url);
    }
    private void select(int tab){
        waitingForSearch=false;
        if(tab==FIND){search();return;}
        closeSearch();
        if(tab==PROFILE){
            web.evaluateJavascript("window.__stillFocus ? window.__stillFocus.profile() : ''",new ValueCallback<String>(){
                public void onReceiveValue(String answer){
                    if(isFinishing()||isDestroyed())return;
                    String user=answer==null?"":answer.replaceAll("[^a-zA-Z0-9._]","");
                    String dest=Routes.profile(user);
                    if(dest!=null&&!user.equals("null"))open(dest);
                    else options();
                }
            });
            return;
        }
        mark(tab);open(tab==HOME?Routes.HOME:Routes.DM);
    }
    private void options(){
        new AlertDialog.Builder(this).setTitle("Your Instagram")
            .setItems(new String[]{"Account settings","Sign in on instagram.com","Refresh this page","Clear local session","About this app"},
            new DialogInterface.OnClickListener(){
                public void onClick(DialogInterface d,int which){
                    switch(which){
                        case 0: open(Routes.HOST+"/accounts/edit/");break;
                        case 1: open(Routes.LOGIN);break;
                        case 2: web.reload();break;
                        case 3: confirmClear();break;
                        case 4: new AlertDialog.Builder(MainActivity.this).setTitle("Bullshit Free Insta")
                                .setMessage("Independent Instagram web client. Hold Home for settings. Sign in only on Instagram’s own page. Your web session stays on this device. Instagram may ask you to sign in again.\n\nHome requests Following. Search is for profiles. Only a Reel opened from Chats can play on its own. Site changes can affect filtering.")
                                .setPositiveButton("Done",null).show();break;
                    }
                }
            }).show();
    }
    private void confirmClear(){
        new AlertDialog.Builder(this).setTitle("Clear local session?")
            .setMessage("This removes Instagram cookies and web data from this app on this device. You’ll need to sign in again.")
            .setNegativeButton("Cancel",null).setPositiveButton("Clear",new DialogInterface.OnClickListener(){
                public void onClick(DialogInterface d,int i){
                    loading();web.stopLoading();web.clearHistory();web.clearCache(true);
                    getPreferences(MODE_PRIVATE).edit().clear().apply();
                    WebStorage.getInstance().deleteAllData();
                    CookieManager.getInstance().removeAllCookies(new ValueCallback<Boolean>(){
                        public void onReceiveValue(Boolean result){
                            CookieManager.getInstance().flush();
                            if(!isDestroyed()&&!isFinishing()){open(Routes.LOGIN);web.clearHistory();}
                        }
                    });
                }
            }).show();
    }
    private LinearLayout searchPanel;
    private EditText query;
    private TextView exact;
    private int resumeTab=HOME;
    private void closeSearch(){
        if(searchPanel==null)return;
        InputMethodManager ime=(InputMethodManager)getSystemService(INPUT_METHOD_SERVICE);
        ime.hideSoftInputFromWindow(query.getWindowToken(),0);
        stage.removeView(searchPanel);
        query=null;searchPanel=null;exact=null;mark(resumeTab);
    }
    private TextView searchAction(String text,int icon){
        TextView row=label(text,16,R.color.ink);
        row.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
        row.setPadding(dp(18),dp(10),dp(18),dp(10));row.setCompoundDrawablePadding(dp(14));
        row.setMinHeight(dp(58));row.setSingleLine(true);row.setEllipsize(TextUtils.TruncateAt.END);
        Drawable d=getDrawable(icon).mutate();d.setTint(color(R.color.pine));
        row.setCompoundDrawablesWithIntrinsicBounds(d,null,null,null);
        row.setFocusable(true);
        row.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x240D8960),
                null,pill(Color.WHITE,16)));
        return row;
    }
    private void doLookup(){
        String dest=Routes.profile(query.getText().toString());
        if(dest==null){query.setError("Enter a valid Instagram username");return;}
        closeSearch();open(dest);
    }
    private void search(){
        if(searchPanel!=null){query.requestFocus();return;}
        resumeTab=selected;mark(FIND);
        searchPanel=new LinearLayout(this);
        searchPanel.setOrientation(LinearLayout.VERTICAL);
        searchPanel.setGravity(Gravity.CENTER_HORIZONTAL);
        searchPanel.setBackgroundColor(color(R.color.paper));
        searchPanel.setClickable(true);
        stage.addView(searchPanel,new FrameLayout.LayoutParams(MATCH,MATCH));
        ScrollView scroll=new ScrollView(this);
        searchPanel.addView(scroll,size(MATCH,MATCH));
        final LinearLayout form=new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(18),dp(16),dp(18),dp(22));
        scroll.addView(form,new FrameLayout.LayoutParams(MATCH,WRAP,Gravity.CENTER_HORIZONTAL));
        scroll.addOnLayoutChangeListener(new View.OnLayoutChangeListener(){
            @Override public void onLayoutChange(View v,int l,int t,int r,int b,int ol,int ot,int or,int ob){
                int margin=Math.max(dp(18),(r-l-dp(600))/2);
                form.setPadding(margin,dp(b-t<dp(340)?6:22),margin,dp(20));
            }
        });
        LinearLayout header=new LinearLayout(this);header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title=label("Search",26,R.color.ink);
        title.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        header.addView(title,new LinearLayout.LayoutParams(0,dp(56),1));
        TextView done=label("Cancel",15,R.color.pine);
        done.setOnClickListener(new View.OnClickListener(){public void onClick(View v){closeSearch();}});
        header.addView(done,size(dp(64),dp(52)));
        form.addView(header,size(MATCH,WRAP));
        query=new EditText(this);
        query.setBackground(pill(color(R.color.line),16));
        query.setHint("Search by username");query.setHintTextColor(color(R.color.muted));
        query.setPadding(dp(16),0,dp(16),0);
        query.setTextColor(color(R.color.ink));query.setTextSize(16);
        query.setSingleLine(true);query.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        query.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        query.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        Drawable glass=getDrawable(R.drawable.search).mutate();
        glass.setTint(color(R.color.muted));query.setCompoundDrawablePadding(dp(10));
        query.setCompoundDrawablesWithIntrinsicBounds(glass,null,null,null);
        form.addView(query,size(MATCH,dp(52)));
        TextView caption=label("Accounts",15,R.color.ink);
        caption.setTypeface(Typeface.DEFAULT_BOLD);caption.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        form.addView(caption,size(MATCH,dp(54)));
        exact=searchAction("",R.drawable.person);
        exact.setVisibility(View.GONE);
        exact.setBackground(pill(color(R.color.active),16));
        exact.setOnClickListener(new View.OnClickListener(){public void onClick(View v){doLookup();}});
        form.addView(exact,size(MATCH,WRAP));
        TextView names=searchAction("Find by name on Instagram",R.drawable.search);
        names.setOnClickListener(new View.OnClickListener(){public void onClick(View v){closeSearch();peopleSearch();}});
        form.addView(names,size(MATCH,WRAP));
        query.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int st,int c,int a){}
            public void onTextChanged(CharSequence s,int start,int before,int count){
                if(exact==null)return;
                String value=s.toString().trim().replaceFirst("^@","");
                exact.setVisibility(Routes.profile(value)!=null?View.VISIBLE:View.GONE);
                exact.setText("Open @"+value);
            }
            public void afterTextChanged(Editable e){}
        });
        query.setOnEditorActionListener(new TextView.OnEditorActionListener(){
            public boolean onEditorAction(TextView v,int id,KeyEvent e){
                if(id==EditorInfo.IME_ACTION_SEARCH){doLookup();return true;}return false;
            }
        });
        query.requestFocus();
        query.post(new Runnable(){public void run(){
            if(query!=null)((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).showSoftInput(query,InputMethodManager.SHOW_IMPLICIT);
        }});
    }
    private void peopleSearch(){
        web.evaluateJavascript("!!(window.__stillFocus && window.__stillFocus.search())",new ValueCallback<String>(){
            public void onReceiveValue(String ok){
                if(isDestroyed()||isFinishing())return;
                mark(FIND);
                if(!"true".equals(ok)){waitingForSearch=true;open(Routes.HOST+"/explore/");}
            }
        });
    }
    private void present(final String url,boolean reveal){
        if(failed||web==null||url==null||!url.equals(web.getUrl()))return;
        String p=Routes.path(url);
        if(p==null){error("Only secure Instagram pages can open here.");return;}
        if(!p.startsWith("/share/reel/"))shortLink=false;
        if(p.equals("/")&&!requestedFollowing&&!url.contains("variant=following")){
            open(Routes.HOME);return;
        }
        if(!p.startsWith("/explore/"))waitingForSearch=false;
        String id=Routes.reelId(p);
        if(Routes.reelRoute(p)&&!Routes.profileGrid(p)){
            if(id==null||!id.equals(reelAccess)){
                open(reelAccess!=null?thread:Routes.HOME);
                return;
            }
        }else{
            reelAccess=null;
            if(Routes.chat(p))thread=url;
        }
        lastPath=p;
        boolean auth=Routes.auth(p);
        // The local filter never runs on Instagram's account or challenge pages.
        if(auth){
            requestedFollowing=false;
            nav.setVisibility(p.startsWith("/accounts/edit")?View.VISIBLE:View.GONE);
            if(reveal)curtain.setVisibility(View.GONE);
            return;
        }
        nav.setVisibility(keyboard&&!wide?View.GONE:View.VISIBLE);
        if(searchPanel==null)mark(Routes.chat(p)||id!=null?CHAT:p.startsWith("/explore/")?FIND:p.equals("/")?HOME:PROFILE);
        final int tag=generation;
        final boolean release=reveal;
        String prep="if(location.origin==='https://www.instagram.com'||location.origin==='https://instagram.com')window.__stillReel="
                +(id==null?"null":JSONObject.quote(id))+";";
        web.evaluateJavascript(prep+script,new ValueCallback<String>(){
            @Override public void onReceiveValue(String ignored){
                if(web!=null&&tag==generation&&release&&!failed)curtain.setVisibility(View.GONE);
            }
        });
    }

    private final class Client extends WebViewClient {
        @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest req){
            if(!req.isForMainFrame())return false;
            String url=req.getUrl().toString(),p=Routes.path(url);
            if(p==null){
                toast("Only instagram.com opens in this app");
                if(!failed)curtain.setVisibility(View.GONE);
                return true;
            }
            if(Routes.reelRoute(p)&&!Routes.profileGrid(p)){
                String id=Routes.reelId(p);
                if(shortLink&&req.isRedirect()&&id!=null&&!p.startsWith("/share/")){
                    shortLink=false;
                    reelAccess=id;
                    return false;
                }
                if(id!=null&&Routes.chat(lastPath)&&req.hasGesture()){
                    shortLink=p.startsWith("/share/reel/");
                    reelAccess=id;return false;
                }
                return id==null||!id.equals(reelAccess);
            }
            if(p.startsWith("/explore/")&&!waitingForSearch&&!lastPath.startsWith("/explore/"))return true;
            return false;
        }
        @Override public void onPageStarted(WebView v,String url,Bitmap icon){
            String p=Routes.path(url);
            if(p==null){v.stopLoading();error("Only secure Instagram pages can open here.");return;}
            if(shortLink&&Routes.reelId(p)!=null&&!p.startsWith("/share/")){
                reelAccess=Routes.reelId(p);shortLink=false;
            }
            if(Routes.reelRoute(p)&&!Routes.profileGrid(p)&&(reelAccess==null||!reelAccess.equals(Routes.reelId(p)))){
                v.stopLoading();open(Routes.chat(lastPath)?thread:Routes.HOME);return;
            }
            loading();
            final int tag=generation;
            v.postDelayed(new Runnable(){public void run(){
                if(tag==generation&&web!=null&&!failed&&curtain.getVisibility()==View.VISIBLE)
                    error("Instagram is taking a while. Check your connection and try again.");
            }},30000);
        }
        @Override public void onPageCommitVisible(WebView v,String url){present(url,true);}
        @Override public void onPageFinished(WebView v,String url){
            if(!url.equals(v.getUrl())||failed)return;
            CookieManager.getInstance().flush();
            if(!Routes.auth(Routes.path(url)))getPreferences(MODE_PRIVATE).edit().putBoolean("opened",true).apply();
            present(url,true);
        }
        @Override public void doUpdateVisitedHistory(WebView v,String url,boolean reload){
            // Single-page transitions do not always deliver onPageStarted.
            if(curtain.getVisibility()!=View.VISIBLE){
                String next=Routes.path(url);
                if(Routes.chat(lastPath)&&Routes.reelId(next)!=null)reelAccess=Routes.reelId(next);
                if(next!=null&&next.startsWith("/explore/")&&!waitingForSearch&&!lastPath.startsWith("/explore/")){
                    open(Routes.HOME);return;
                }
                present(url,false);
            }
        }
        @Override public void onReceivedError(WebView v,WebResourceRequest req,WebResourceError e){
            if(req.isForMainFrame())error("Couldn’t reach Instagram. Check your connection and try again.");
        }
        @Override public void onReceivedHttpError(WebView v,WebResourceRequest req,WebResourceResponse response){
            if(req.isForMainFrame()&&response.getStatusCode()>=500)error("Instagram is unavailable right now.");
        }
        @Override public boolean onRenderProcessGone(WebView v,RenderProcessGoneDetail reason){
            stage.removeView(v);web=null;v.destroy();recreate();return true;
        }
    }
    private final class Chrome extends WebChromeClient {
        @Override public boolean onShowFileChooser(WebView view,ValueCallback<Uri[]> callback,FileChooserParams params){
            if(Routes.path(view.getUrl())==null)return false;
            if(upload!=null)upload.onReceiveValue(null);
            upload=callback;
            Intent pick=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("*/*").putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"image/*","video/*"});
            try{startActivityForResult(pick,MEDIA);}catch(ActivityNotFoundException e){finishPick(null);}
            return true;
        }
    }
    private void finishPick(Uri item){
        if(upload!=null){upload.onReceiveValue(item!=null?new Uri[]{item}:null);upload=null;}
    }
    @Override protected void onActivityResult(int req,int result,Intent data){
        super.onActivityResult(req,result,data);
        if(req!=MEDIA)return;
        Uri item=result==RESULT_OK&&data!=null?data.getData():null;
        if(item!=null&&"content".equals(item.getScheme())&&web!=null&&Routes.path(web.getUrl())!=null){
            try{
                String mime=getContentResolver().getType(item);
                if(mime!=null&&(mime.startsWith("image/")||mime.startsWith("video/"))){finishPick(item);return;}
            }catch(SecurityException ignored){}
        }
        finishPick(null);
    }
    @Override public void onBackPressed(){
        if(searchPanel!=null){closeSearch();return;}
        if(web==null){super.onBackPressed();return;}
        if(reelAccess!=null){reelAccess=null;open(thread);return;}
        if(failed){open(Routes.HOME);return;}
        if(web.canGoBack()){
            WebBackForwardList list=web.copyBackForwardList();
            int current=list.getCurrentIndex();
            for(int i=current-1;i>=0;i--){
                String p=Routes.path(list.getItemAtIndex(i).getUrl());
                if(p!=null&&(!Routes.reelRoute(p)||Routes.profileGrid(p))&&!p.startsWith("/explore/")
                        &&(!Routes.auth(p)||Routes.auth(lastPath))){
                    web.goBackOrForward(i-current);return;
                }
            }
        }
        super.onBackPressed();
    }
    @Override protected void onPause(){
        if(web!=null){web.onPause();CookieManager.getInstance().flush();}
        super.onPause();
    }
    @Override protected void onResume(){super.onResume();if(web!=null)web.onResume();}
    @Override protected void onDestroy(){
        finishPick(null);
        if(web!=null){stage.removeView(web);web.stopLoading();web.destroy();web=null;}
        super.onDestroy();
    }
}
