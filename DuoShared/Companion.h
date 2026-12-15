// Read the same databases, skill counters and formation rules used by v0.88.
// All managed references are local to the current UnityMain callback.
#pragma once
struct ArtInfo { S name; int type=0,tiers=0,limit[4]={}; };
static unordered_map<int,ArtInfo> arts;
static unordered_map<int,S> monsters;
static void artCatalog(P game,P progress,bool battle){
    if(arts.empty())each(field(progress,"_skills"),[](int id,P v){
        auto& a=arts[id];a.name=str(field(v,"Name"));a.type=val(v,"Type");
        Array limits(field(v,"CumulativeUseThresholds"));
        if(limits.step==1){
            a.tiers=min(4,limits.n);
            for(int j=0;j<a.tiers;j++)a.limit[j]=limits.bytes[j];
        }
    });
    if(battle&&monsters.empty()){
        P db=field(field(game,"_gameResourceProvider"),"_gameDatabase");
        each(field(db,"<CombatActorInfos>k__BackingField"),[](int id,P v){monsters[id]=str(field(v,"Name"));});
    }
}
static S artName(int id){
    if(!id)return "普通攻击";
    return arts.count(id)&&!arts[id].name.empty()?arts[id].name:"招式 "+to_string(id);
}
static void spellBook(S& out,P game,P progress,P team){
    artCatalog(game,progress,false);
    for(int i=0;i<5;i++)if(num(one(team,"IsActorInTeam",i))){
        Array list(one(progress,"GetSkills",i));
        for(int j=0;j<min(list.n,512);j++){
            P skill=list.at(j);
            int id=val(skill,"Item1"),uses=val(skill,"Item3"),level=val(skill,"Item4");
            if(!arts.count(id))continue;
            auto& a=arts[id];
            if(a.type<1||a.type>3)continue;
            int next=0,need=0;
            for(int k=max(level,1);k<a.tiers;k++)if(a.limit[k]>uses){
                need=a.limit[k]-uses;next=k+1;break;
            }
            row(out,"XS",i,a.name,level,uses,next,need,a.tiers);
        }
    }
}
static int heroIndex(int id){
#ifdef DUO_PAL3A
    return id>=101&&id<=105?id-101:-1;
#else
    switch(id){case 101:return 0;case 104:return 1;case 105:case 106:return 2;
        case 107:return 3;case 102:return 4;default:return -1;}
#endif
}
// ReadOnlyCollection<T> is backed by an array in BattleDefinitions.
static P collectionArray(P list){
    P a=field(list,"list");if(!a)a=field(list,"_list");
    if(!a)a=list;
    P buf=field(a,"_items");return buf?buf:a;
}
static void combatNotes(S& out,P game,P session,P progress,P inv){
    artCatalog(game,progress,true);catalog(inv);
    P list=field(session,"_actors");Array actors(field(list,"_items"));
    int n=min(actors.n,val(list,"_size")),team=0;bool center=false;P allies[5]={};
    for(int j=0;j<n;j++){
        P actor=actors.at(j),init=field(actor,"Initial");
        int slot=val(actor,"NativeIndex",-1);
        if(val(init,"Side",-1)==0&&slot<5){
            if(val(actor,"Slot")==5)center=true;
            int i=heroIndex(val(init,"ActorId"));
            if(i>=0){team|=1<<i;allies[i]=actor;}
        }
    }
    for(int j=0;j<n;j++){
        P actor=actors.at(j),init=field(actor,"Initial"),def=field(actor,"Definition");
        int slot=val(actor,"NativeIndex",-1);
        if(val(init,"Side",-1)!=1||slot<5||slot>=11)continue;
        int item=duoInt(def,"CorpseItem"),skill=duoInt(def,"CorpseSkill"),id=val(init,"ActorId");
        if(item<=0)continue;
        S enemy=monsters.count(id)?monsters[id]:"敌方 "+to_string(slot-4);
        row(out,"XC",enemy,items.count(item)?items[item].name:"尸块 "+to_string(item),artName(skill),
            duoInt(def,"CorpsePercent"),val(actor,"CorpseItem")?3:val(actor,"Hp")<=0||val(actor,"Escaped")?2:center?1:0);
    }
    P defs=duoProp(session,"get_Definitions","<Definitions>k__BackingField");
    Array combos(collectionArray(duoProp(defs,"get_Combos","<Combos>k__BackingField")));
    P rules=call(session,"FormationRules"),formation=call(session,"FormationActors");
    for(int j=0;j<min(combos.n,64);j++){
        P combo=combos.at(j),req=duoProp(combo,"get_Requirement","<Requirement>k__BackingField");
        Array members(collectionArray(duoProp(req,"get_Members","<Members>k__BackingField")));
        if(members.n<1)continue;
        int first=heroIndex(members.integer(0)),trigger=duoInt(req,"TriggerSkillId");
        if(first<0)continue;
        S title=str(duoProp(combo,"get_Name","<Name>k__BackingField"));
        P verdict=rules&&formation?call(rules,"CanCoAttack",{&first,&trigger,req,formation}):nullptr;
        int who=num(field(verdict,"<ActorIndex>k__BackingField"),-1);
        S why=verdict?str(duoProp(verdict,"get_FailureReason","<FailureReason>k__BackingField")):"暂时无法判断";
        int missing=-1;
        for(int k=0;k<min(4,members.n);k++){
            int id=heroIndex(members.integer(k));
            if(id>=0&&!(team&(1<<id))){missing=id;break;}
        }
        bool ready=verdict&&num(call(verdict,"get_Allowed"))&&missing<0;
        if(ready&&trigger>0){
            P known=field(allies[first],"Skills");
            Array list(field(known,"_items"));bool learned=false;
            for(int k=0;k<min(list.n,val(known,"_size"));k++){
                P skill=list.at(k);
                if(val(skill,"Id")==trigger&&val(skill,"Mastered")){learned=true;break;}
            }
            if(!learned){ready=false;who=first;why="尚未习得起手招式";}
        }
        row(out,"XJ",title,first,artName(trigger),why,who,missing,ready?1:0);
    }
}
static P duoClass(const char* space,const char* name){
    size_t n=0;P* a=domain_get_assemblies(domain_get(),&n);
    for(size_t j=0;j<n;j++)if(P c=class_from_name(assembly_get_image(a[j]),space,name))return c;
    return nullptr;
}
static bool changeLeader(P game,P player,int target){
    static P c=duoClass("Pal3.Core.Command.SceCommands","ActorEnablePlayerControlCommand");
    if(!c||!class_get_method_from_name(c,".ctor",1))return false;
    P command=object_new(c);if(!command)return false;
    one(command,".ctor",target);
    if(duoInt(command,"ActorId",-1)!=target)return false;
    call(game,"Execute",{command});
    return num(call(player,"GetPlayerActorId"),-1)==target;
}
static void leaders(S& out,P game,P scene,P team,P player,bool active,int action,int target,int expected,int token){
    bool maze=active&&val(call(scene,"GetSceneInfo"),"SceneType",-1)==2;
#ifndef DUO_PAL3A
    maze=maze&&!val(field(game,"_sailingMiniGame"),"_running");
#endif
    int current=num(call(player,"GetPlayerActorId"),-1),mask=0;
    if(maze)for(int j=0;j<5;j++)if(num(one(team,"IsActorInTeam",j)))mask|=1<<j;
    int key=maze?num(call(scene,"GetHashCode")):0;
    if(action==12){
        bool ok=maze&&current==expected&&token==key&&target>=0&&target<5&&(mask&(1<<target));
        if(ok&&target!=current)ok=changeLeader(game,player,target);
        row(out,"R",S(ok?"已切换领队":"当前无法更换领队"));
        current=num(call(player,"GetPlayerActorId"),-1);
    }
    if(maze&&current>=0&&current<5&&(mask&(1<<current))&&(mask&(mask-1)))row(out,"XL",current,mask,key);
}
// NativeRenderTradeBrowser sets the selected row as _preferred on every rebuild.
// Hover/focus alone is not a purchase selection. Never call trade or equip from here.
static void compareShop(S& out,P game,P progress,P inv,P team){
    P menu=field(game,"_mainMenu");
    if(val(menu,"_nativePage",-1)!=10)return;
    P view=field(menu,"_nativeView"),context=field(menu,"_nativeTradeScrollContext");
    if(!context||!val(context,"Purchase")||!num(call(view,"get_IsVisible")))return;
    S label=str(call(field(view,"_preferred"),"get_name"));
    if(label.empty())return;
    catalog(inv);
    int item=0,type=0;
    for(auto& e:items)if(e.second.name==label&&e.second.type>=7&&e.second.type<=11){
        if(item)return; // Ambiguous names do not justify an attribute prediction.
        item=e.first;type=e.second.type;
    }
    if(!item)return;
    int start=type==11?0:type==8?1:type==7?2:type==9?3:4;
    row(out,"XT",label,start,item,num(one(inv,"GetQuantity",item)));
    for(int id=0;id<5;id++){
        if(!num(one(team,"IsActorInTeam",id)))continue;
        for(int slot=start;slot<=(start==4?5:start);slot++){
            if(!num(call(progress,"CanEquip",{&id,&slot,&item})))continue;
            int k=num(call(progress,"GetEquipment",{&id,&slot}));
            Array before(one(progress,"GetCurrentAttributes",id)),after(call(progress,"PreviewEquipmentAttributes",{&id,&slot,&item}));
            if(before.n<7||after.n<7)continue;
            row(out,"XD",id,slot,k&&items.count(k)?items[k].name:"未装备",
                    after.integer(3)-before.integer(3),after.integer(4)-before.integer(4),
                    after.integer(5)-before.integer(5),after.integer(6)-before.integer(6));
        }
    }
}
static void companion(S& out,P game,P scene,P player,P inv,P progress,P team,P session,
                      int page,int action,int id,int who,int slot,bool active,bool fighting,int state){
    P dialogue=field(game,"_dialogueManager");
    if(scene&&!fighting){
        S line=str(field(dialogue,"_pageText"));
        if(!line.empty())row(out,"XH",line);
    }
    if(action==12||(page==0&&active))leaders(out,game,scene,team,player,active,action,id,who,slot);
    if(!scene||!progress||!inv||!team)return;
    if(fighting)combatNotes(out,game,session,progress,inv);
    else{
        compareShop(out,game,progress,inv,team);
        if(page==2&&state==1)spellBook(out,game,progress,team);
    }
}
