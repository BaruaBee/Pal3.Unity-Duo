// Pinned to Pal3.Unity v0.96 Android arm64. Runs only on the UnityMain looper.
// Use exported IL2CPP reflection APIs. No hooks, instruction patches or object addresses.
#include <jni.h>
#include <dlfcn.h>
#include <android/log.h>
#include <algorithm>
#include <cstdint>
#include <cstring>
#include <cmath>
#include <string>
#include <vector>
#include <unordered_map>
using namespace std;
using P=void*;
using S=std::string;
#define API(X) \
 X(P,domain_get,()) X(P,thread_current,()) X(P*,domain_get_assemblies,(P,size_t*)) \
 X(P,assembly_get_image,(P)) X(P,class_from_name,(P,const char*,const char*)) \
 X(P,class_get_parent,(P)) X(P,object_get_class,(P)) X(const char*,class_get_name,(P)) \
 X(P,class_get_field_from_name,(P,const char*)) X(P,class_get_method_from_name,(P,const char*,int)) \
 X(P,field_get_value_object,(P,P)) X(void,field_static_get_value,(P,P)) X(void,field_set_value,(P,P,P)) \
 X(P,runtime_invoke,(P,P,P*,P*)) X(P,runtime_invoke_convert_args,(P,P,P*,int,P*)) \
 X(P,object_new,(P)) X(P,object_unbox,(P)) X(P,value_box,(P,P)) X(int,class_value_size,(P,uint32_t*)) \
 X(bool,class_is_valuetype,(P)) X(P,class_get_element_class,(P)) X(uint32_t,array_length,(P)) \
 X(int,array_element_size,(P)) X(uint32_t,array_object_header_size,()) X(uint32_t,object_header_size,()) \
 X(size_t,field_get_offset,(P)) X(const uint16_t*,string_chars,(P)) X(int,string_length,(P)) \
 X(P,class_get_type,(P)) X(P,type_get_object,(P)) X(P,get_corlib,()) X(void,field_set_value_object,(P,P,P))
#define DECL(R,N,A) static R (*N)A;
API(DECL)
static P mainClass,roleType,clockClass,buttonClass;
static bool init(){
    static P lib=nullptr;static bool ready=false;
    if(!ready){
        if(!lib)lib=dlopen("libil2cpp.so",RTLD_NOW|RTLD_NOLOAD);
        if(!lib)return false;
#define BIND(R,N,A) N=reinterpret_cast<decltype(N)>(dlsym(lib,"il2cpp_" #N));if(!N)return false;
        API(BIND)
        ready=true;
    }
    if(!thread_current()||!domain_get())return false;
    if(mainClass)return true;
    size_t n=0;P* aa=domain_get_assemblies(domain_get(),&n);
    for(size_t i=0;i<n;i++){
        P img=assembly_get_image(aa[i]);
        if(!mainClass)mainClass=class_from_name(img,"Pal3.Game","Pal3");
        if(!roleType)roleType=class_from_name(img,"Pal3.Core.Contract.Enums","PlayerActorId");
        if(!buttonClass)buttonClass=class_from_name(img,"UnityEngine.UI","Button");
        if(!clockClass)clockClass=class_from_name(img,"UnityEngine","Time");
    }
    return mainClass!=nullptr;
}
static P cls(P o){return o?object_get_class(o):nullptr;}
static P findField(P c,const char* k){
    for(;c;c=class_get_parent(c))if(P f=class_get_field_from_name(c,k))return f;
    return nullptr;
}
static P field(P o,const char* k){
    P f=findField(cls(o),k);return f?field_get_value_object(f,o):nullptr;
}
static P invoke(P c,P o,const char* k,initializer_list<P> args={}){
    if(!c)return nullptr;
    P m=class_get_method_from_name(c,k,(int)args.size());if(!m)return nullptr;
    P argv[6]={},err=nullptr;copy(args.begin(),args.end(),argv);
    P result=runtime_invoke(m,o,argv,&err);
    if(err){__android_log_print(ANDROID_LOG_WARN,"PalDuo","Managed exception %s.%s",class_get_name(c),k);return nullptr;}
    return result;
}
static P call(P o,const char* k,initializer_list<P> args={}){return invoke(cls(o),o,k,args);}
static P one(P o,const char* k,int v){return call(o,k,{&v});}
static int sizeOf(P c){
    uint32_t align=0;return c&&class_is_valuetype(c)?class_value_size(c,&align):0;
}
static int num(P o,int fallback=0){
    switch(sizeOf(cls(o))){
        case 1:return *static_cast<uint8_t*>(object_unbox(o));
        case 2:return *static_cast<uint16_t*>(object_unbox(o));
        case 4:return *static_cast<int*>(object_unbox(o));
        default:return fallback;
    }
}
static int val(P o,const char* k,int def=0){return num(field(o,k),def);}
static float real(P o,const char* k){
    P v=field(o,k);return sizeOf(cls(v))==4?*static_cast<float*>(object_unbox(v)):0;
}
template<class T> static void put(P o,const char* k,T x){
    P f=findField(cls(o),k);
    if(f&&sizeOf(cls(field_get_value_object(f,o)))==sizeof(T))field_set_value(o,f,&x);
}
// JNI uses modified UTF-8, including one three-byte sequence per UTF-16 surrogate.
static S str(P o){
    if(!o||strcmp(class_get_name(cls(o)),"String"))return "";
    S s;auto b=string_chars(o);
    for(int i=0,n=min(400,string_length(o));i<n;i++){
        unsigned a=b[i];
        if(a<128)s+=a<32?' ':char(a);
        else if(a<2048){s+=char(192|(a>>6));s+=char(128|(a&63));}
        else{s+=char(224|(a>>12));s+=char(128|((a>>6)&63));s+=char(128|(a&63));}
    }return s;
}
struct Array {
    P array=nullptr,elem=nullptr;int n=0,step=0;uint8_t* bytes=nullptr;
    explicit Array(P a){
        if(!a||!strstr(class_get_name(cls(a)),"[]"))return;
        array=a;elem=class_get_element_class(cls(a));n=array_length(a);step=array_element_size(cls(a));
        bytes=(uint8_t*)a+array_object_header_size();
    }
    P at(int i)const{
        if(i<0||i>=n||!elem||step<=0)return nullptr;
        P p=bytes+i*step;
        if(class_is_valuetype(elem))return value_box(elem,p);
        return step==sizeof(P)?*(P*)p:nullptr;
    }
    int integer(int i)const{return step==4&&i>=0&&i<n?((int*)bytes)[i]:0;}
};
template<class F> static void each(P dict,F fn){
    P a=field(dict,"_entries");if(!a)a=field(dict,"entries");
    Array entries(a);int count=val(dict,"_count",val(dict,"count",entries.n));
    for(int i=0;i<min({entries.n,count,4096});i++){
        P e=entries.at(i);if(!e||val(e,"hashCode",-1)<0)continue;
        P v=field(e,"value");if(v)fn(val(e,"key"),v);
    }
}
static S as(const S& x){return x;}
static S as(int x){return to_string(x);}
template<class... T> static void row(S& out,S name,T... args){
    out+=name;((out+="\t"+as(args)),...);out+='\n';
}
#include "Exploration.h"
static int save(P saves){
    if(!num(call(saves,"CanSave")))return -1;
    for(int i=99;i>=1;i--){
        if(i==98)continue; // PAL3A reserves this slot for completion saves.
        P exists=one(saves,"SaveSlotExists",i);
        if(exists&&!num(exists))return num(one(saves,"SaveGameStateToSlot",i))?i:-3;
    }return -2;
}
static S saveFailure(P game,int code){
    if(code==-2)return "没有空白的存档槽";
    if(code==-3)return "写入存档失败";
    P settings=field(game,"_gameSettings");
    P scene=call(field(game,"_sceneManager"),"GetCurrentScene");
    P info=scene?call(scene,"GetSceneInfo"):nullptr;
    if(info&&val(info,"SceneType",-1)==2&&!(settings&&num(call(settings,"get_AllowMazeSaving"))))
        return "迷宫内未开启迷宫随时存档";
    return "当前位置或状态无法存档";
}
static int settingBool(P settings,const char* getter){
    if(!settings)return 0;
    P v=call(settings,getter);
    return v&&num(v)?1:0;
}
static bool setMazeSaving(P settings,int wanted){
    if(!settings)return false;
    P method=class_get_method_from_name(cls(settings),"TrySaveGlobalSettings",4);
    if(!method)return false;
    bool combat=settingBool(settings,"get_IsTurnBasedCombatEnabled")!=0;
    P sv=call(settings,"get_GameSpeed");
    if(!sv||sizeOf(cls(sv))!=4)return false;
    float speed=*static_cast<float*>(object_unbox(sv));
    bool allow=wanted!=0;
    P error=nullptr,invokeError=nullptr;
    P args[4]={&combat,&speed,&allow,&error};
    P result=runtime_invoke(method,settings,args,&invokeError);
    if(invokeError||error||!result||!num(result))return false;
    return settingBool(settings,"get_AllowMazeSaving")==(wanted?1:0);
}
static bool use(P progress,int item,int who){
    if(!progress||!roleType)return false;
    P m=class_get_method_from_name(cls(progress),"TryUseFieldItem",2);
    if(!m)return false;
    P args[]={value_box(class_from_name(get_corlib(),"System","Int32"),&item),who<0?nullptr:value_box(roleType,&who)};
    P err=nullptr;P ret=runtime_invoke_convert_args(m,progress,args,2,&err);
    return !err&&num(ret);
}
struct Item{int id,qty,type;S name,desc;};
static unordered_map<int,Item> items;
static void catalog(P inv){
    if(!items.empty())return;
    each(field(inv,"_gameItemInfos"),[](int k,P v){
        if(k>0)items[k]={k,0,val(v,"Type"),str(field(v,"Name")),str(field(v,"Description"))};
    });
}
static void bag(S& out,P inv,P progress,int target,int chosen,int slot){
    catalog(inv);
    each(field(inv,"_items"),[&](int k,P v){
        int q=num(v);if(q<=0)return;
        auto it=items.find(k);if(it==items.end())return;
        auto& a=it->second;
        row(out,"I",k,q,a.type,a.name,a.desc);
        if(k==chosen&&slot>=0&&slot<=5&&num(call(progress,"CanEquip",{&target,&slot,&k}))){
            Array before(one(progress,"GetCurrentAttributes",target)),after(call(progress,"PreviewEquipmentAttributes",{&target,&slot,&k}));
            if(before.n>=7&&after.n>=7)row(out,"D",after.integer(3)-before.integer(3),after.integer(4)-before.integer(4),after.integer(5)-before.integer(5),after.integer(6)-before.integer(6));
        }
    });
}
static void party(S& out,P game,P progress,P team,int flags,bool combat){
    catalog(field(game,"_inventoryManager"));
    if(flags&128)for(int id:{1,2})row(out,"F",id,num(one(field(game,"_favorManager"),"GetFavorByActor",id)));
    if(combat)return;
    for(int id=0;id<=4;id++){
        if(!num(one(team,"IsActorInTeam",id)))continue;
        Array a(one(progress,"GetCurrentAttributes",id)),b(one(progress,"GetMaximumAttributes",id));
        if(a.n<7||b.n<3)continue;
        row(out,"P",id,str(one(progress,"GetName",id)),num(one(progress,"GetLevel",id)),a.integer(0),b.integer(0),a.integer(1),b.integer(1),a.integer(2),b.integer(2),a.integer(3),a.integer(4),a.integer(5),a.integer(6),num(one(progress,"GetExperience",id)));
        for(int j=0;j<6;j++){
            int k=num(call(progress,"GetEquipment",{&id,&j}));
            if(items.count(k))row(out,"E",id,j,items[k].name);
        }
    }
}
static unordered_map<S,bool> rewarded;
static unordered_map<S,int> uses;
#include "BattleTempo.h"
static void battle(S& out,P bm,P session,int flags){
    P list=field(session,"_actors");Array a(field(list,"_items"));
    for(int i=0;i<min(a.n,val(list,"_size"));i++){
        P actor=a.at(i),init=field(actor,"Initial");if(!init)continue;
        int id=val(init,"ActorId",-1);bool alive=val(actor,"Alive")&&val(actor,"Hp")>0;
        if(val(init,"Side",-1)==1){
            S key=str(field(init,"InstanceId"));
            if((flags&0xf0000)&&!key.empty()&&!rewarded.count(key)){
                // Keep the shared catalog immutable. Only the current enemy receives a copy.
                P def=field(actor,"Definition"),copy=call(def,"MemberwiseClone");
                P destination=findField(cls(actor),"Definition");
                if(copy&&destination&&cls(copy)==cls(def)){
                    int rates[]={1,2,5,10};
                    for(int j=0;j<2;j++){
                        const char* k=j?"<MoneyReward>k__BackingField":"<ExperienceReward>k__BackingField";
                        int amount=val(copy,k);
                        if(amount>0&&amount<=1000000)put(copy,k,amount*rates[(flags>>(16+j*2))&3]);
                    }
                    field_set_value_object(actor,destination,copy);
                    rewarded[key]=true;
                }
            }
            if(alive&&(flags&8))put(actor,"Hp",1);
            continue;
        }
        id=val(field(actor,"Definition"),"<Identity>k__BackingField",id);
        if(id<0||id>4||val(init,"Side",-1)!=0)continue;
        Array maxes(field(actor,"Attributes"));
        if(flags&0x400000){
            P skills=field(actor,"Skills");Array all(field(skills,"_items"));
            for(int k=0;k<min(all.n,val(skills,"_size"));k++){
                P skill=all.at(k);int count=val(skill,"Uses");
                S key=to_string(id)+":"+to_string(val(skill,"Id"));
                if(uses.count(key)&&count>uses[key]&&count<10000){
                    count+=4*(count-uses[key]);put(skill,"Uses",count);
                }
                uses[key]=count;
            }
        }
        const char* key[]={"Hp","Sp","Mp"};
        if(alive)for(int j=0;j<3;j++)if((flags&(1<<j))&&maxes.integer(j)>0)put(actor,key[j],maxes.integer(j));
        row(out,"B",id,val(actor,"Hp"),maxes.integer(0),val(actor,"Sp"),maxes.integer(1),val(actor,"Mp"),maxes.integer(2),val(actor,"Gauge"));
    }
    row(out,"A",num(call(bm,"get_AutomaticBattleEnabled")));
}
// Use the original Button listener. It checks CanCommitSelection, cancels
// the script waiter and restores the state that owned this dialogue.
static P choiceButton(P item){
    if(!item||!buttonClass)return nullptr;
    bool inactive=false;
    if(P btn=call(item,"GetComponentInChildren",{type_get_object(class_get_type(buttonClass)),&inactive}))
        if(cls(btn)==buttonClass)return btn;
    // Some Unity player builds strip the non-generic lookup. Search active
    // Selectables, accepting only a Button inside this exact choice object.
    P f=findField(buttonClass,"s_Selectables"),all=nullptr;
    if(!f)return nullptr;
    field_static_get_value(f,&all);
    Array buttons(all);
    P root=call(item,"get_transform");
    for(int j=0;root&&j<buttons.n;j++){
        P btn=buttons.at(j);
        if(cls(btn)!=buttonClass)continue;
        P tr=call(btn,"get_transform");
        for(int d=0;tr&&d<6;d++,tr=call(tr,"get_parent"))
            if(tr==root)return btn;
    }
    return nullptr;
}
static bool choose(P dm,P item){
    P button=choiceButton(item);
    if(!button||!num(call(dm,"CanCommitSelection",{item,button})))return false;
    if(class_get_method_from_name(cls(button),"Press",0))call(button,"Press");
    else call(call(button,"get_onClick"),"Invoke");
    return !field(dm,"_selectionOwner");
}
// Only integers/keys survive between ticks. Each presentation of a question
// gets its own ticket, including repeats of the same script offset.
static S questionKey;
static int ticket=0;
static bool isSymbol(const S& area,int sid,int pc){
    #include "symbols.inc"
    return false;
}
static bool location(P owner,S& area,int& sid,int& pc){
    S script=str(field(owner,"_scriptFile"));
    P position=call(field(owner,"_scriptDataReader"),"get_Position");
    if(script.size()<7||sizeOf(cls(position))!=8)return false;
    int64_t offset=*static_cast<int64_t*>(object_unbox(position));
    if(offset<=0||offset>10000000)return false;
    area=script.substr(script.size()-7,3);
    for(char& c:area)if(c>='A'&&c<='Z')c+='a'-'A';
    sid=val(owner,"<ScriptId>k__BackingField");pc=int(offset);
    return true;
}
// Only respond to the current screen's two native buttons, with a unique
// matching PAL3A command 185 still waiting in the script manager.
static bool symbols(P game,P screen,P* pair,S& area,int& sid,int& pc){
    if(!buttonClass||!num(call(screen,"get_CanAcceptInput")))return false;
    P root=field(screen,"Root");
    if(!root)return false;
    // FortuneTellingMiniGame captures both buttons for its native highlight action.
    P target=field(field(screen,"Primary"),"m_target");
    pair[0]=field(target,"first");pair[1]=field(target,"second");
    if(!pair[0]||!pair[1]){
        int count=num(call(root,"get_childCount"));
        P type=type_get_object(class_get_type(buttonClass));
        for(int j=0;j<min(count,64);j++){
            P child=one(root,"GetChild",j);
            S name=str(call(child,"get_name"));
            if(name!="Choice1"&&name!="Choice2")continue;
            bool inactive=false;
            P btn=call(call(child,"get_gameObject"),"GetComponentInChildren",{type,&inactive});
            if(btn)pair[name=="Choice1"?0:1]=btn;
        }
    }
    for(int i=0;i<2;i++){
        P btn=pair[i];
        if(!btn||strcmp(class_get_name(cls(btn)),"MiniGameButton")||
           call(call(btn,"get_transform"),"get_parent")!=root||
           str(call(btn,"get_name"))!=(i==0?"Choice1":"Choice2"))return false;
    }
    P list=field(field(game,"_scriptManager"),"_runningScripts");
    Array runners(field(list,"_items"));int found=0;
    for(int i=0;i<min(runners.n,val(list,"_size"));i++){
        S region;int id,pos;
        if(location(runners.at(i),region,id,pos)&&isSymbol(region,id,pos)){
            area=region;sid=id;pc=pos;found++;
        }
    }
    return found==1;
}
static void decision(S& out,P game,int request,int index,int expected){
    P dm=field(game,"_dialogueManager"),owner=field(dm,"_selectionOwner");
    P list=field(dm,"_selectionButtons");
    int count=val(list,"_size"),sid=0,pc=0;S area;
    P pair[2]={},host=field(game,"_miniGameHost");
    P screen=owner?nullptr:call(host,"get_Current");
    Array buttons(field(list,"_items"));
    if(owner){
        if(count<2||count>10||!location(owner,area,sid,pc)||!buttons.at(0)){questionKey.clear();return;}
    }else{
        if(!screen||!symbols(game,screen,pair,area,sid,pc)){questionKey.clear();return;}
        count=2;
    }
    int hash=num(call(screen?pair[0]:buttons.at(0),"GetHashCode"));
    S key=area+"."+as(sid)+"."+as(pc)+"."+as(count)+"."+as(hash);
    if(key!=questionKey){
        questionKey=key;ticket=ticket>=2000000000?1:ticket+1;
    }
    if(request==ticket&&expected==count&&index>=0&&index<count){
        if(screen){
            call(call(pair[index],"get_onClick"),"Invoke");
            if(call(host,"get_Current")!=screen){questionKey.clear();return;}
        }else if(choose(dm,buttons.at(index))){questionKey.clear();return;}
        row(out,"J",ticket);
    }
    row(out,"H",area,sid,pc,count,ticket);
}
static S sideName(P game,const S& city,int sid,int story){
    auto var=[&](uint16_t key){return num(call(field(game,"_userVariableManager"),"Get",{&key}),-1);};
    auto have=[&](int id){return num(one(field(game,"_inventoryManager"),"HaveItem",id))!=0;};
    auto inTeam=[&](int id){return num(one(field(game,"_teamManager"),"IsActorInTeam",id))!=0;};
    #include "side.inc"
    return "";
}
static S lastGrid;
static int gridAge=0;
static void mapData(S& out,P game,P scene,P player,int flags,bool refresh){
    P tm=call(scene,"GetTilemap"),info=call(scene,"GetSceneInfo");
    int z=num(call(player,"get_LastKnownLayerIndex"),-1);
    P pos=call(player,"get_LastKnownTilePosition");
    if(!info||!pos||!tm||z<0||z>=num(call(tm,"GetLayerCount")))return;
    P layer=one(tm,"GetLayer",z);int w=val(layer,"Width"),h=val(layer,"Height");
    if(w<1||h<1||int64_t(w)*h>4000000)return;
    P mn=field(layer,"GameBoxMinWorldPosition");
    float ox=real(mn,"X"),oy=real(mn,"Z");
    P city=field(info,"CityName"),room=field(info,"SceneName");
    S key=str(city)+"."+str(room)+"."+to_string(z);
    S title=str(invoke(cls(field(game,"_saveManager")),nullptr,"GetSaveLocation",{city,room}));
    P entity=field(field(game,"_playerGamePlayManager"),"_playerActorGameEntity");
    P rot=call(call(entity,"get_Transform"),"get_EulerAngles");
    int px=val(pos,"m_X",val(pos,"x",-1)),py=val(pos,"m_Y",val(pos,"y",-1));
    if(px<0||py<0||px>=w||py>=h)return;
    // Tile X points opposite Unity X. Camera forward at yaw 0 is down on the fixed map.
    P cam=call(field(field(game,"_cameraManager"),"_cameraTransform"),"get_EulerAngles");
    float angle=real(cam,"y");
    int heading=cam&&isfinite(angle)?int(lround(angle*10)):-1;
    row(out,"M",key,title.empty()?key:title,w,h,px,py,int(real(rot,"y")),z,heading);
    bool rebuild=key!=lastGrid||refresh||++gridAge>100;
    if(rebuild){
        Array tiles(field(layer,"Tiles"));
        auto offset=[&](const char* name){P f=findField(tiles.elem,name);return f?int(field_get_offset(f))-int(object_header_size()):-1;};
        int obstacle=offset("IsObstacle"),dist=offset("DistanceToNearestObstacle"),floor=offset("FloorType");
        if(tiles.n>=w*h&&min({obstacle,dist,floor})>=0&&max({obstacle,dist,floor})<tiles.step){
            S r;r.reserve(w*h/4);
            static const char hex[]="0123456789abcdef";
            int mask=0;
            for(int i=0;i<w*h;i++){
                auto t=tiles.bytes+i*tiles.step;
                if(!t[obstacle]&&t[dist]&&t[floor]!=1)mask|=1<<(i%4);
                if(i%4==3||i==w*h-1){r+=hex[mask];mask=0;}
            }
            row(out,"G",r);lastGrid=key;gridAge=0;
        }
    }
    // UserVariableManager.Get is read-only. Refresh immediately on story changes.
    uint16_t mainStory=0x8000;
    int story=num(call(field(game,"_userVariableManager"),"Get",{&mainStory}),-1);
    static int lastStory=-1;
    if(!rebuild&&story==lastStory&&gridAge%4!=0)return;
    row(out,"O",story);lastStory=story;
    mapLoot(out,scene,flags,z,w,h,ox,oy);
    if(story<=0)return;
    S area=str(city);
    for(char& c:area)if(c>='A'&&c<='Z')c+='a'-'A';
    auto point=[&](int sid,int x,int y,const S& label){
        if(x>=-1&&x<=w&&y>=-1&&y<=h)
            row(out,"T",sid,clamp(x,0,w-1),clamp(y,0,h-1),label,sideName(game,area,sid,story));
    };
    each(call(scene,"GetAllSceneObjects"),[&](int id,P obj){
        if(!val(obj,"_isActivated"))return;
        P data=call(obj,"get_ObjectInfo");
        int kind=val(data,"Type"),script=val(data,"ScriptId");
        if(script<2000||script>=6000||val(data,"LayerIndex",-1)!=z)return;
        if(kind!=0&&kind!=16&&kind!=20)return;
        if(!val(data,"Times"))return;
        P box=field(data,"TileMapTriggerRect");
        int l=val(box,"Left"),t=val(box,"Top"),r=val(box,"Right"),b=val(box,"Bottom");
        if(kind==0){
            if((l||t||r||b)&&l<=r&&t<=b&&l<w&&r>=0&&t<h&&b>=0)
                point(script,(max(l,0)+min(r,w-1))/2,(max(t,0)+min(b,h-1))/2,"走近");
            return;
        }
        P v=field(data,"GameBoxPosition");if(!v)return;
        point(script,int((real(v,"X")-ox)/12),int((real(v,"Z")-oy)/12),"调查");
    });
    each(call(scene,"GetAllActors"),[&](int id,P actor){
        if(!actor||!num(call(actor,"get_IsActive")))return;
        int script=num(call(actor,"GetScriptId"));
        if(script<2000||script>=6000)return;
        P npc=call(actor,"get_Info");
        if(!npc||val(npc,"LayerIndex",-1)!=z)return;
        P unit=one(scene,"GetActorGameEntity",id);
        P v=call(call(unit,"get_Transform"),"get_Position");if(!v)return;
        point(script,int((-20*real(v,"x")-ox)/12),int((20*real(v,"z")-oy)/12),"交谈");
    });
}
static int previousState=-1,speedUsed=0;
static void travel(P game,P progress,int flags,bool active){
    P actor=field(field(game,"_playerGamePlayManager"),"_playerActor");
    int speed=active?((flags>>12)&3):0;
    int amount[]={0,15,20,30};
    if(actor&&(speedUsed||speed)){
        int mode=1;P current=one(actor,"GetMovementSpeed",mode);
        float v=current?*static_cast<float*>(object_unbox(current)):0;
        if(speedUsed&&v==amount[speedUsed]&&speedUsed!=speed)call(actor,"ResetMoveSpeed");
        if(speed&&(!speedUsed||v!=amount[speed])&&(!field(actor,"_overwrittenMoveSpeed")))one(actor,"ChangeMoveSpeed",amount[speed]);
        speedUsed=speed;
    }
    if(!active||!(flags&(16|32)))return;
    P data=one(progress,"Get",0);if(!data)return;
    float remaining=real(data,"FieldExperienceBoostRemaining");
    int effects=val(data,"ActiveFieldEffects");
    if(remaining>0&&effects==0)effects=16;
    if(flags&16)effects|=3;
    if(flags&32)effects|=16;
    put(data,"ActiveFieldEffects",effects);put(data,"FieldExperienceBoostRemaining",max(remaining,1.5f));
}
#define DUO_PAL3A
#include "MiniPanel.h"
#include "Companion.h"
static S poll(int page,int flags,int action,int id,int who,int slot){
    if(!init())return "W\t等待游戏引擎\n";
    P root=findField(class_get_parent(mainClass),"_instance"),game=nullptr;
    if(root)field_static_get_value(root,&game);
    if(!game){tempo(nullptr,1);return "W\t等待主界面\n";}
    if(action==-2){tempo(game,1);return {};}
    P gsm=field(game,"_gameStateManager"),player=field(game,"_playerActorManager");
    P inv=field(game,"_inventoryManager"),progress=field(game,"_playerProgressManager"),team=field(game,"_teamManager");
    P saves=field(game,"_saveManager"),bm=field(game,"_battleManager"),session=call(bm,"get_Session");
    P settings=field(game,"_gameSettings");
    P scene=call(field(game,"_sceneManager"),"GetCurrentScene");
    int state=num(call(gsm,"GetCurrentState"),-1);
    bool active=state==1&&scene&&inv&&progress&&team&&num(call(player,"IsPlayerInputEnabled"))&&num(call(player,"IsPlayerActorControlEnabled"))&&!session;
    bool fighting=session&&state==4;
    tempo(game,fighting?1+min(2,(flags>>20)&3):1);
    S out;
    if(!fighting&&duoMini(out,game,action,id,who,slot)){
        questionKey.clear();
        return out;
    }
    if(action==15||action==16){
        if(action==15)listHistory(out,saves);
        else if(loadHistory(out,game,saves,active,id,who)){
            lastGrid.clear();previousState=-1;questionKey.clear();
            return out; // The previous scene may already have been disposed.
        }
        action=0;
    }
    companion(out,game,scene,player,inv,progress,team,session,page,action,id,who,slot,active,fighting,state);
    if(action==12)action=0;
    if(action==11)action=0; // A closed screen must not receive stale input.
    if(action==7&&fighting){bool on=id!=0;call(bm,"SetAutomaticBattle",{&on});}
    else if(action==13){
        bool ok=setMazeSaving(settings,id);
        row(out,"R",S(ok?(id?"已开启迷宫随时存档":"已关闭迷宫随时存档"):"无法修改迷宫随时存档，请稍后再试"));
    }else if(action==14){
        P pm=field(game,"_playerGamePlayManager"),movement=pm?field(pm,"_playerActorMovementController"):nullptr;
        P script=field(game,"_scriptManager"),sm=field(game,"_sceneManager");
        bool ok=active&&movement&&scene&&script&&sm
            &&!num(call(sm,"get_IsLoadingScene"))
            &&!num(call(sm,"get_IsOverworldSuspendedForBattle"))
            &&!num(call(saves,"get_IsRestoring"))
            &&num(call(script,"GetNumberOfRunningScripts"))==0;
        S result=ok?str(call(movement,"RecoverStuckPlayer",{scene})):"请在可自由行动时使用脱困。";
        if(ok&&result.empty())result="未能检查脱困状态，请稍后再试";
        row(out,"R",result);
    }else if(action>0&&action!=9){
        S result="当前不可操作";
        if(active){
            bool member=who>=0&&who<=4&&num(one(team,"IsActorInTeam",who));
            if(action==1&&(member||who==-1)&&num(one(inv,"GetQuantity",id))>0){
                int before=num(one(inv,"GetQuantity",id));
                bool ok=use(progress,id,who);
                if(ok&&(flags&64)&&num(one(inv,"GetQuantity",id))==before-1){int count=1;call(inv,"TryAdd",{&id,&count});}
                result=ok?"已使用":"此物品或目标当前不可用";
            }
            if(action==2&&member&&slot>=0&&slot<6)
                result=num(call(progress,"TryEquip",{&who,&slot,&id}))?"已更换装备":"无法装备";
            if(action>=3&&action<=5){
                int saved=save(saves);
                if(saved<=0)result=saveFailure(game,saved)+"，操作已取消";
                else{
                    result="已存入第 "+to_string(saved)+" 槽";
                    if(action==4){
                        put(inv,"_money",min(2000000000,val(inv,"_money"))+10000);
                        result+="，金钱增加一万";
                    }
                    if(action==5){
                        for(int a=0;a<5;a++)if(num(one(team,"IsActorInTeam",a)))for(int j=0;j<3;j++)call(progress,"RestoreAttribute",{&a,&j});
                        result+="，全队已恢复";
                    }
                }
            }
            if(action==6)call(field(game,"_touchControlUIManager"),"OpenMenu");
            if(action==8){
                catalog(inv);
                int qty=3;
                if(items.count(id)&&items[id].type!=6){
                    int saved=save(saves);
                    result=saved<=0?saveFailure(game,saved)+"，操作已取消":
                        num(call(inv,"TryAdd",{&id,&qty}))?"已备份至 "+to_string(saved)+" 槽，获得 "+items[id].name+" ×3":"无法添加";
                }
            }
        }
        if(action!=6)row(out,"R",result);
    }
    row(out,"S",state,num(call(inv,"GetTotalMoney")),active?1:0,fighting?1:0);
    row(out,"Y",settingBool(settings,"get_AllowMazeSaving"),settings?1:0);
    if(scene&&!fighting)decision(out,game,action==9?id:0,who,slot);
    else {questionKey.clear();}
    if(page==3&&scene&&state==1){
        P loc=call(scene,"GetSceneInfo");
        row(out,"L",str(field(loc,"CityName")));
    }
    if(progress)travel(game,progress,flags,active);
    if(fighting)battle(out,bm,session,flags);
    else{rewarded.clear();uses.clear();}
    if(state==1&&scene&&page==0)mapData(out,game,scene,player,flags,previousState!=1||action==-1);
    else lastGrid.clear();
    if((page==1||page==2||page==3)&&progress&&team&&scene&&inv&&state==1){
        party(out,game,progress,team,flags,false);
        if(page==1)bag(out,inv,progress,who,id,slot);
    }
    if(page==4&&state==1&&inv&&scene){
        catalog(inv);
        for(auto& [k,v]:items)if(v.type!=6&&!v.name.empty())row(out,"I",k,3,v.type,v.name,v.desc);
    }
    previousState=state;return out;
}
extern "C" JNIEXPORT jstring JNICALL Java_duo_Game_tick(JNIEnv* env,jclass,jint page,jint flags,jint action,jint id,jint who,jint slot){
    S result=poll(page,flags,action,id,who,slot);
    return env->NewStringUTF(result.c_str());
}
