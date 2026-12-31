#pragma once
#include <climits>

// A single native clock covers every field item. Track only the bits added by
// the panel. Never renew an item's timer or clear an effect we didn't supply.
class FieldAssist {
    int owner=0,owned=0;
    bool synthetic=false;
public:
    void sync(P progress,int flags){
        int wanted=((flags&16)?3:0)|((flags&32)?16:0);
        if(!wanted&&!owned)return;
        P data=one(progress,"Get",0);
        if(!data){*this={};return;}
        int key=num(call(data,"GetHashCode"));
        float seconds=real(data,"FieldExperienceBoostRemaining");
        int bits=val(data,"ActiveFieldEffects");
        if(key!=owner||seconds<=0){owned=0;synthetic=false;}
        owner=key;
        // v0.99 reads a positive timer without a mask as legacy 神炼水.
        int native=seconds>0?((bits?bits:16)&~owned):0;
        if(!native&&synthetic)seconds=0;
        owned=wanted&~native;
        synthetic=owned&&!native;
        int merged=native|wanted;
        if(bits!=merged)put(data,"ActiveFieldEffects",merged);
        if(!native)put(data,"FieldExperienceBoostRemaining",synthetic?1.5f:0.f);
    }
};

class MoveAssist {
    int owner=0,id=-1,applied=0;
    bool half=false;
    void release(P actor){
        if(applied&&actor&&num(call(actor,"GetHashCode"))==owner&&
           val(actor,"_overwrittenMoveSpeed",-1)==applied)
            call(actor,"ResetMoveSpeed");
        applied=0;id=-1;half=false;
    }
public:
    void sync(P game,P scene,int rate){
        if(!rate&&!applied)return;
        P pm=field(game,"_playerGamePlayManager"),actor=field(pm,"_playerActor");
        int key=num(call(actor,"GetHashCode"));
        if(applied&&(!actor||key!=owner))
            release(scene?one(scene,"GetActor",id):nullptr);
        if(!actor)return;
        P actions=field(pm,"_playerActorActionController");
        if(!rate||num(call(actions,"get_IsPerformingScriptAction"))||
           num(call(field(pm,"_playerActorMovementController"),"get_HasScriptedMovement"))){
            release(actor);return;
        }
        S action=str(call(actions,"GetCurrentAction"));
        bool walk=action=="c02";
        if(!walk&&action!="c03"){release(actor);return;}
        // Nullable<uint> boxes as UInt32 when present. Respect script overrides.
        int current=val(actor,"_overwrittenMoveSpeed",-1);
        if(current!=-1&&current!=applied){applied=0;return;}
        int run[]={10,15,20,30};
        int target=run[rate];
        // The game's ChangeMoveSpeed accepts whole units only. Alternate 7/8
        // while walking at 1.5x instead of permanently rounding 7.5 up.
        if(walk){
            if(rate==1)half=!half;
            target=(target+(rate==1&&half?1:0))/2;
        }
        if(current!=target)one(actor,"ChangeMoveSpeed",target);
        owner=key;id=num(call(actor,"get_Id"),-1);applied=target;
    }
};

static FieldAssist fieldAssist;
static MoveAssist moveAssist;

static S useFromBag(P progress,P inv,int id,int who,bool keep){
    int before=num(one(inv,"GetQuantity",id));
    if(!use(progress,id,who))return "此物品或目标当前不可用";
    if(keep&&before>0&&num(one(inv,"GetQuantity",id))==before-1){
        // Restore exactly one consumed item, including legacy stacks over 99.
        // SetQuantity keeps the native bag order index in sync with the count.
        call(inv,"SetQuantity",{&id,&before});
        if(num(one(inv,"GetQuantity",id))!=before)return "已使用，物品数量未能恢复";
    }
    return "已使用";
}

static S addMoney(P inv){
    int before=num(call(inv,"GetTotalMoney"),-1);
    if(before<0)return "无法读取金钱";
    int amount=min(10000,INT_MAX-before);
    if(!amount)return "金钱已达上限";
    put(inv,"_money",before+amount);
    int after=num(call(inv,"GetTotalMoney"),before);
    return after>before?"金钱增加 "+to_string(after-before)+" 文":"未能增加金钱";
}

static S grantFromBag(P game,P saves,P inv,int id,const S& name){
    int before=num(one(inv,"GetQuantity",id),-1);
    int capacity=num(one(inv,"GetGrantCapacity",id),-1);
    if(before<0||capacity<0)return "无法读取背包容量";
    if(!capacity)return "物品数量已达上限";
    int qty=min(3,capacity);
    int saved=save(saves);
    if(saved<=0)return saveFailure(game,saved)+"，操作已取消";
    bool ok=num(call(inv,"TryAdd",{&id,&qty}));
    int delta=num(one(inv,"GetQuantity",id),before)-before;
    if(!ok||delta<=0)return "无法添加";
    return "已备份至 "+to_string(saved)+" 槽，获得 "+name+" ×"+to_string(delta);
}
