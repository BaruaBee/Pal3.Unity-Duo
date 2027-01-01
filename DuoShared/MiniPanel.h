// Shared by the two pinned v0.99.3 players. Never keep Unity objects between polls.
#pragma once
static P duoProp(P o,const char* getter,const char* backing){
    P x=field(o,backing);
    return x?x:call(o,getter);
}
static int duoInt(P o,const char* key,int fallback=0){
    S backing=S("<")+key+">k__BackingField";
    return num(duoProp(o,(S("get_")+key).c_str(),backing.c_str()),fallback);
}
static P duoCurrent(P game){
    P host=field(game,"_miniGameHost");
    P screen=call(host,"get_Current");
    if(!screen)screen=field(field(host,"Runtime"),"<Current>k__BackingField");
#ifndef DUO_PAL3A
    if(!screen){
        P replay=duoProp(field(game,"_mainMenu"),"get_TitleReplays","<TitleReplays>k__BackingField");
        P rt=duoProp(replay,"get_Runtime","<Runtime>k__BackingField");
        screen=duoProp(rt,"get_Current","<Current>k__BackingField");
    }
#endif
    return screen;
}
static S duoText(P text){
    return str(duoProp(text,"get_text","m_text"));
}
// NavLayer is row-major. Keep this cache separate from the exploration map.
static void duoMap(S& out,P owner,P tilemap,int key,bool force){
    if(!tilemap||num(call(tilemap,"GetLayerCount"))<1)return;
    P layer=one(tilemap,"GetLayer",0);
    int w=val(layer,"Width"),h=val(layer,"Height");
    if(w<1||h<1||int64_t(w)*h>4000000)return;
    static int prev=0,age=0;
    if(force||key!=prev||++age>=55){
        Array tiles(field(layer,"Tiles"));
        auto offset=[&](const char* name){P f=findField(tiles.elem,name);return f?int(field_get_offset(f))-int(object_header_size()):-1;};
        int obstacle=offset("IsObstacle"),dist=offset("DistanceToNearestObstacle");
        if(tiles.n<w*h||min(obstacle,dist)<0||max(obstacle,dist)>=tiles.step)return;
        S grid;grid.reserve((w*h+3)/4);
        for(int i=0,mask=0;i<w*h;i++){
            auto t=tiles.bytes+i*tiles.step;
#ifdef DUO_PAL3A
            bool clear=!t[obstacle]&&t[dist]>0;
#else
            bool clear=t[dist]>1;
#endif
            if(clear)mask|=1<<(i%4);
            if(i%4==3||i==w*h-1){grid+="0123456789abcdef"[mask];mask=0;}
        }
        row(out,"MG",w,h,grid);age=0;prev=key;
    }
    auto point=[&](P pos,int kind){
        if(sizeOf(cls(pos))!=12)return;
        int zero=0;
        P xy=call(tilemap,"GetTilePosition",{object_unbox(pos),&zero});
        int x=val(xy,"m_X",val(xy,"x",-1)),y=val(xy,"m_Y",val(xy,"y",-1));
        if(x>=0&&y>=0&&x<w&&y<h)row(out,"MP",kind,x,y);
    };
    point(field(owner,"_position"),0);
#ifdef DUO_PAL3A
    for(int k=1;k<=3;k++){
        P list=field(owner,k==1?"_traps":k==2?"_ghosts":"_fixed");
        Array items(field(list,"_items"));
        for(int j=0;j<min({items.n,val(list,"_size"),256});j++){
            P item=items.at(j);
            if(!item)continue;
            if(k==3)point(call(call(field(item,"Model"),"get_transform"),"get_position"),1);
            else if(k==2)point(field(item,"Position"),2);
            else if(val(item,"Active",1)){
                point(field(item,"Position"),3);
                if((val(item,"Type")==1||val(item,"Type")==3)&&item!=field(owner,"_placingTrap")){
                    P rect=field(item,"InfoRect");
                    if(rect)row(out,"MP",4,val(rect,"Left")+1,val(rect,"Top")+1);
                }
            }
        }
    }
#endif
}
#ifdef DUO_PAL3A
// Decode a tap in tile coordinates. Only the editing cursor can move directly.
// During play let the original pathfinder walk the character to the selected tile.
static void duoGhostTap(P owner,int phase,int op){
    P map=field(owner,"_map"),layer=one(map,"GetLayer",0);
    int xy[2]={(op>>15)&32767,op&32767},zero=0;
    if(xy[0]>=val(layer,"Width")||xy[1]>=val(layer,"Height")||val(owner,"_disposed"))return;
    P world=call(map,"GetWorldPosition",{xy,&zero});
    if(sizeOf(cls(world))!=12)return;
    if(phase==2){
        if(num(call(owner,"Walkable",{object_unbox(world)})))
            call(owner,"SetDestination",{object_unbox(world)});
    }else if(phase==0&&val(owner,"_editing")){
        P bounded=call(owner,"ClampEditingPosition",{object_unbox(world)});
        if(sizeOf(cls(bounded))!=12)return;
        P cursor=call(owner,"Ground",{object_unbox(bounded)});
        P target=findField(cls(owner),"_position");
        if(!target||sizeOf(cls(cursor))!=12||cls(cursor)!=cls(field(owner,"_position")))return;
        field_set_value(owner,target,object_unbox(cursor));
        call(owner,"UpdatePendingPlacementDirection",{object_unbox(cursor)});
    }
}
#else
static void duoSki(S& out,P session,P st,int id,bool force){
    P route=field(session,"_route");
    Array distances(field(route,"Distances"));
    int n=distances.n;
    if(n<1566||distances.step!=4)return;
    auto ds=(float*)distances.bytes;
    float length=ds[n-1],progress=real(session,"_distance");
    if(!isfinite(length)||!isfinite(progress)||length<=0)return;
    auto pct=[&](float d){return int(clamp(d/length,0.f,1.f)*10000);};
    // Sample by arc length so markers and the skier use the same scale.
    static int sent=0;
    if(force||sent!=id){
        Array points(field(route,"Points"));
        if(points.n==n&&points.step==12){
            auto xyz=(float*)points.bytes;
            S line="MR";
            int j=0;
            for(int i=0;i<=160;i++){
                float at=length*(i/160.f);
                while(j<n-1&&ds[j]<at)++j;
                line+="\t"+to_string(int(xyz[j*3]*100))+"\t"+to_string(int(xyz[j*3+2]*100));
            }
            out+=line+"\n";sent=id;
        }
    }
    row(out,"MB",val(session,"_ballVisible")?pct(real(session,"_ballDistance")):-1,
        duoInt(st,"WarningVisible"),duoInt(st,"Success"),val(session,"_overflow"));
    // Same six nodes as SkiSession v0.99.3. This is a course preview, not collision detection.
    int step=(n-6*260)/6;
    row(out,"MS",pct(progress),duoInt(st,"Seconds"),val(field(st,"_collected"),"_size"),
        pct(ds[300+step]),pct(ds[300+step*2]),pct(ds[300+step*3]),
        pct(ds[300+step*4]),pct(ds[300+step*5]),pct(ds[300+step*6]));
}
#endif
// M: kind, canvas instance, phase, accepts input, detail, caption.
// Only send the action to the exact instance and phase that produced the controls.
static bool duoMini(S& out,P game,int action,int token,int op,int expected){
    P screen=duoCurrent(game),canvas=field(screen,"_owner");
    S title=str(call(canvas,"get_name"));
    int kind=0,phase=0,detail=0;
    P owner=nullptr; S caption;
    bool ready=num(call(screen,"get_CanAcceptInput"));
#ifdef DUO_PAL3A
    if(title!="永安当捉鬼")return false; // Includes neither dialogue nor command 185.
    kind=5;
    owner=field(field(game,"_miniGameHost"),"_nativeGhostRound");
    if(!owner||val(owner,"_disposed"))return false;
    phase=val(owner,"_confirmEditingExit")?9:val(owner,"_finished")?10+duoInt(field(owner,"_result"),"Stage"):
          !val(owner,"_editing")?2:val(owner,"_propsMode")?1:0;
    caption=duoText(field(owner,"_selection"));
    detail=phase==0?int(field(owner,"_placingTrap")!=nullptr):val(owner,"_prop");
#else
    P st=nullptr;
    if(title=="古董鉴定"||title=="古董鑑定")kind=1;
    else if(title=="打苍蝇")kind=2;
    else if(title=="滑雪 · 冰风谷"||title=="滑雪 · 冰風谷")kind=3;
    else if(!screen){
        owner=field(game,"_sailingMiniGame");
        if(!val(owner,"_running")||!num(call(owner,"get_CanControl")))return false;
        kind=4;canvas=field(owner,"_hud");ready=true;
        phase=val(owner,"_segment");detail=val(owner,"_hp");
        // The UI Toolkit HUD split its old status text into three labels.
        caption=duoText(field(owner,"_routeLabel"));
        S health=duoText(field(owner,"_healthLabel")),gear=duoText(field(owner,"_speedLabel"));
        if(caption.empty())caption="航段 "+to_string(phase+1);
        caption+=" · "+(health.empty()?"船体 "+to_string(detail):health);
        if(!gear.empty()){
            static const char* gears[]={"一挡","二挡","三挡","四挡"};
            static const char* speeds[]={"低速","中速","高速","全速"};
            for(int i=0;i<4;i++)if(gear==gears[i]){gear=speeds[i];break;}
            caption+=" · "+gear;
        }
    }else return false;
    if(kind==1||kind==3){
        owner=field(field(screen,"Tick"),"m_target");
        if(owner&&strcmp(class_get_name(cls(owner)),kind==1?"AppraisalSession":"SkiSession"))owner=nullptr;
        st=field(owner,"_state");phase=duoInt(st,"Mode",-1);
        if(kind==3&&phase==3)detail=duoInt(st,"Score");
        if(kind==1){
            if(val(owner,"_exitRequested"))phase=-1;
            if(phase==0&&duoInt(st,"StudyZoomed"))phase=7;
            detail=duoInt(st,"SelectedSide",-1);
        }
    }
#endif
    int id=num(call(canvas,"GetInstanceID"));
    if(!id)id=num(call(canvas,"GetHashCode"));
    if(!id||!canvas)return false;
    row(out,"M0",kind,id,phase,ready?1:0,detail,caption);
    bool act=ready&&action==11&&id==token&&expected==phase&&owner;
#ifdef DUO_PAL3A
    if(phase>=9){
        row(out,"ME",val(owner,"_won"),val(owner,"_level")+1,duoText(field(owner,"_hint")));
        if(act){
            if(op==8&&(phase==9||phase==12||phase==14||phase==15||phase==16||phase==17))call(owner,"Primary");
            else if(op==9&&(phase==9||phase==15||phase==16))call(owner,"Next");
        }
    }else{
        row(out,"MH",val(owner,"_level")+1,num(call(field(owner,"_inventory"),"GetTotalMoney")),
            val(owner,"_hp"),int(ceil(real(owner,"_time"))),duoText(field(owner,"_hint")));
        P cursor=field(owner,"_position");
        bool allowed=phase==0&&sizeOf(cls(cursor))==12&&num(call(owner,"PlacementAllowed",{object_unbox(cursor)}));
        row(out,"MC",allowed?1:0,val(owner,"_bossHp"),val(owner,"_selected"));
        duoMap(out,owner,field(owner,"_map"),id,action==-1||(action==11&&op==99));
        if(act){
            if((op&0x40000000)!=0)duoGhostTap(owner,phase,op);
            else if((op==1||op==2)&&!field(owner,"_placingTrap"))one(owner,"Select",op==1?-1:1);
            else if(op==3&&phase!=2)call(owner,"ToggleEditingMode");
            else if(op==4)call(owner,"PrimaryFromButton");
            else if(op==5&&phase==0)call(owner,"Delete");
            else if(op==6&&phase!=2&&!field(owner,"_placingTrap"))call(owner,"Next");
            else if(op==7)call(owner,"Leave");
        }
    }
#else
    if(kind==4){
        duoMap(out,owner,field(field(owner,"_navigation"),"Tiles"),id^(phase<<16),action==-1||(action==11&&op==99));
        if(act&&op>=1&&op<=4)one(owner,"SetGear",op-1);
    }
    if(kind==3){
        duoSki(out,owner,st,id,action==11&&op==99);
        if(act&&phase==1&&(op==1||op==2))call(owner,op==1?"Jump":"Accelerate");
        if(act&&(phase==0||phase==3)&&op==3)call(owner,"Acknowledge");
    }
    if(kind==1&&act){
        if(phase==7&&op==4)call(owner,"Begin");
        else if(phase==7&&op==5)call(owner,"StudyOverview");
        else if(phase==1&&(op==1||op==2))one(owner,"SelectSide",op-1);
        else if(phase==1&&op==3&&detail>=0)call(owner,"Confirm");
        else if((phase==4||phase==5)&&op==6)call(owner,"Acknowledge");
    }
#endif
    return true;
}
