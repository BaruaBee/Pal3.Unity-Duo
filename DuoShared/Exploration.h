#pragma once
// Called on UnityMain. Do not retain managed objects between ticks.
struct DuoAutoSlot {
    int index;
    S primary,backup;
    int ticket=0;
    bool recovered=false;
    explicit DuoAutoSlot(int slot):index(slot){}
};
static DuoAutoSlot autoSlots[]={DuoAutoSlot(0),DuoAutoSlot(100),DuoAutoSlot(101),DuoAutoSlot(102),DuoAutoSlot(103)};
static int autoTicket=0;

static void listHistory(S& out,P saves){
    row(out,"AL");
    if(!saves){row(out,"R",S("等待游戏载入"));return;}
    // Full validation once on opening/refreshing, never on every frame.
    for(auto& entry:autoSlots){
        entry.ticket=0;
        P card=one(saves,"GetSlotCardData",entry.index);
        P rev=field(card,"Revision");
        if(!rev||!num(call(rev,"get_Occupied")))continue;
        entry.primary=str(field(rev,"_primary"));
        entry.backup=str(field(rev,"_backup"));
        entry.recovered=val(card,"RecoveredBackup")!=0;
        if(val(card,"Readable")&&!val(card,"CompletionSave")&&
           !(entry.recovered?entry.backup:entry.primary).empty()){
            autoTicket=autoTicket>=0x7ffffffe?1:autoTicket+1;
            entry.ticket=autoTicket;
        }
        P modified=field(card,"Modified");
        uint64_t ticks=0;
        if(sizeOf(cls(modified))==8)memcpy(&ticks,object_unbox(modified),8);
        // The slot card already holds local wall time. Strip DateTimeKind bits.
        ticks&=0x3fffffffffffffffULL;
        row(out,"AC",entry.index,entry.ticket,str(field(card,"Location")),
            to_string(ticks/10000),entry.recovered?1:0,val(card,"Money"));
    }
}

static bool loadHistory(S& out,P game,P saves,bool active,int slot,int ticket){
    auto fail=[&](const char* reason){row(out,"R",S(reason));return false;};
    P menu=field(game,"_mainMenu");
    bool title=num(call(menu,"get_IsInInitView"))!=0;
    if((!active&&!title)||!saves||num(call(saves,"get_IsRestoring"))||
       !num(call(saves,"get_CanLoadFromCurrentLocation"))||
       num(call(field(game,"_scriptManager"),"GetNumberOfRunningScripts"),-1)!=0||
       num(call(field(game,"_sceneManager"),"get_IsLoadingScene")))
        return fail("请在主菜单或允许读档的场景中恢复");
    if(!num(call(menu,"get_HasMenuHost"))||field(menu,"_slotProgress"))return fail("读档菜单尚未就绪");
    for(auto& entry:autoSlots){
        if(!ticket||slot!=entry.index||ticket!=entry.ticket)continue;
        P card=one(saves,"GetSlotCardData",slot);
        P revision=field(card,"Revision");
        if(!revision||!val(card,"Readable")||val(card,"CompletionSave")||
           str(field(revision,"_primary"))!=entry.primary||
           str(field(revision,"_backup"))!=entry.backup||
           (val(card,"RecoveredBackup")!=0)!=entry.recovered){
            listHistory(out,saves);
            return fail("自动存档已变化，请重新选择");
        }
        // Reuse the game's load validation, UI handoff and rollback path.
        int before=val(saves,"_loadGeneration");
        // LoadSlot now opens a delayed overlay bound to the upper menu.
        // A lower-screen request has no upper save page and no mouse click.
        P selected=call(revision,"ForSelection",{&entry.recovered});
        P restore=class_get_method_from_name(cls(menu),"RestoreSlot",3);
        P intType=class_from_name(get_corlib(),"System","Int32");
        if(!selected||!restore||!intType)return fail("读档接口不可用");
        P args[]={value_box(intType,&slot),selected,nullptr},error=nullptr;
        runtime_invoke_convert_args(restore,menu,args,3,&error);
        if(error)return fail("读档未完成，请查看上屏");
        if(before==val(saves,"_loadGeneration")&&!num(call(saves,"get_IsRestoring")))
            return fail("未能读档，请刷新或查看上屏");
        for(auto& item:autoSlots)item.ticket=0;
        row(out,"AR");
        return true;
    }
    return fail("请刷新后重新选择存档");
}

static void mapLoot(S& out,P scene,int flags,int z,int w,int h,float ox,float oy){
    if(!(flags&0xc000))return;
    each(call(scene,"GetAllSceneObjects"),[&](int id,P obj){
        const char* type=class_get_name(cls(obj));
        bool item=!strcmp(type,"CollectableObject");
        bool small=!strcmp(type,"ChestObject");
        if(item?!(flags&0x4000):(!(flags&0x8000)||(!small&&strcmp(type,"RareChestObject"))))return;
        if(!val(obj,"_isActivated"))return;
        P data=call(obj,"get_ObjectInfo");
        if(val(data,"LayerIndex",-1)!=z)return;
        // Use the actual interaction conditions (including hidden items already owned),
        // ignoring only the player's distance. No pickup/interaction is triggered.
        float distance=0;
        if(!num(call(obj,"IsDirectlyInteractable",{&distance})))return;
        if(!item&&num(call(obj,"get_UsesNativeChest"))&&!val(data,"Times"))return;
        if(small){
            if(num(call(obj,"get_UsesNativeChest"))){
                if(!num(call(obj,"CanStartNativeChest41")))return;
            }else if(!num(call(obj,"get_CanCollectReward")))return;
        }
        P v=field(data,"GameBoxPosition");if(!v)return;
        int x=int(floor((real(v,"X")-ox)/12)),y=int(floor((real(v,"Z")-oy)/12));
        if(x>=0&&x<w&&y>=0&&y<h)row(out,"LO",item?1:2,x,y);
    });
}
