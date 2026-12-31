// Host tests for the exact helper code used by both Android bridges.
#include <algorithm>
#include <cassert>
#include <climits>
#include <initializer_list>
#include <iostream>
#include <string>
using namespace std;
using S=string;
struct Mock {
    int key=1,id=0,speed=-1,bits=0,count=0,money=0;
    float timer=0;
    S action="c02";
    bool script=false,healing=true,usable=true;
    Mock *hero=nullptr,*old=nullptr;
};
using P=void*;
static int backups=0,slot=42;
static int save(P){++backups;return slot;}
static S saveFailure(P,int){return "failed";}
static bool use(P p,int,int){
    auto* x=(Mock*)p;
    if(!x->usable||!x->count)return false;
    --x->count;return true;
}
static P field(P p,const S& k){
    if(k=="_playerActor")return ((Mock*)p)->hero;
    return p;
}
static int val(P p,const S& k,int fallback=0){
    auto* x=(Mock*)p;
    if(!x)return fallback;
    if(k=="ActiveFieldEffects")return x->bits;
    assert(k=="_overwrittenMoveSpeed");return x->speed;
}
static float real(P p,const S& k){
    assert(k=="FieldExperienceBoostRemaining");return ((Mock*)p)->timer;
}
static void put(P p,const S& k,float n){
    assert(k=="FieldExperienceBoostRemaining");((Mock*)p)->timer=n;
}
static void put(P p,const S& k,int n){
    if(k=="ActiveFieldEffects")((Mock*)p)->bits=n;
    else {assert(k=="_money");((Mock*)p)->money=n;}
}
static P boxed(int n){static int box;box=n;return &box;}
static int num(P p,int fallback=0){return p?*(int*)p:fallback;}
static S str(P p){return p?*(S*)p:"";}
static P one(P p,const S& k,int n){
    auto* x=(Mock*)p;if(!p)return nullptr;
    if(k=="Get")return p;
    if(k=="GetActor")return x->old&&x->old->id==n?x->old:nullptr;
    if(k=="GetQuantity")return &x->count;
    if(k=="GetGrantCapacity"){
#ifndef DUO_PAL3A
        if(x->healing)return boxed(max(0,99-x->count));
#endif
        return boxed(INT_MAX-x->count);
    }
    assert(k=="ChangeMoveSpeed");x->speed=n;return nullptr;
}
static P call(P p,const S& k,initializer_list<P> args={}){
    auto* x=(Mock*)p;if(!p)return nullptr;
    if(k=="GetHashCode")return &x->key;
    if(k=="get_Id")return &x->id;
    if(k=="GetTotalMoney")return &x->money;
    if(k=="GetCurrentAction")return &x->action;
    if(k=="ResetMoveSpeed"){x->speed=-1;return nullptr;}
    if(k=="get_IsPerformingScriptAction"||k=="get_HasScriptedMovement")return boxed(x->script);
    assert(args.size()==2);
    int qty=num(*(args.begin()+1));
    if(k=="SetQuantity"){x->count=qty;return nullptr;}
    assert(k=="TryAdd"&&qty>0&&qty<=num(one(p,"GetGrantCapacity",0)));
    x->count+=qty;return boxed(1);
}
#include "../../DuoShared/FieldAssist.h"

int main(){
    for(int first:{16,32}){
        FieldAssist f;
        Mock x;
        f.sync(&x,48);assert(x.bits==19);
        for(int j=0;j<240;++j){
            x.timer-=.1f;
            f.sync(&x,first);
            assert(x.bits==(first==16?3:16)&&x.timer==1.5f);
        }
        f.sync(&x,0);assert(!x.bits&&!x.timer);
        for(int native:{0,1,2,3,4,8,16,19}){
            x.bits=native;x.timer=5;
            f.sync(&x,48);assert(x.timer==5&&x.bits==(native|19));
            x.timer=.5f;f.sync(&x,first);assert(x.timer==.5f);
            f.sync(&x,0);
            assert(x.timer==.5f&&x.bits==(native?native:16));
        }
        x.bits=8;x.timer=.2f;f.sync(&x,48);
        x.timer=0;x.bits=0;f.sync(&x,48);
        assert(x.bits==19&&x.timer==1.5f);
        ++x.key;x.bits=16;x.timer=55;f.sync(&x,0);
        assert(x.bits==16&&x.timer==55);
    }
    Mock x,a,b;
    MoveAssist movement;
    x.hero=&a;b.key=2;b.id=1;
    for(int i=1;i<=3;i++){
        int speed[]={0,15,20,30};
        x.action="c02";movement.sync(&x,&x,i);
        int n=a.speed;movement.sync(&x,&x,i);
        assert(n+a.speed==speed[i]);
        x.action="c03";movement.sync(&x,&x,i);assert(a.speed==speed[i]);
        x.action="c01";movement.sync(&x,&x,i);assert(a.speed==-1);
    }
    x.action="c03";movement.sync(&x,&x,2);
    x.old=&a;x.hero=&b;movement.sync(&x,&x,3);
    assert(a.speed==-1&&b.speed==30);
    x.script=true;movement.sync(&x,&x,3);assert(b.speed==-1);
    b.speed=11;x.script=false;movement.sync(&x,&x,3);assert(b.speed==11);
    b.speed=-1;movement.sync(&x,&x,3);movement.sync(&x,&x,0);assert(b.speed==-1);

    for(int n:{1,96,97,98,99,100,INT_MAX-1,INT_MAX}){
        x.count=n;
        useFromBag(&x,&x,1,0,true);assert(x.count==n);
        x.usable=false;useFromBag(&x,&x,1,0,true);assert(x.count==n);
        x.usable=true;useFromBag(&x,&x,1,0,false);assert(x.count==n-1);
        x.count=n;backups=0;
        int capacity=num(one(&x,"GetGrantCapacity",1)),delta=min(3,capacity);
        auto msg=grantFromBag(&x,&x,&x,1,"test");
        assert(x.count==n+delta&&backups==(delta?1:0));
        if(delta)assert(msg.find("×"+to_string(delta))!=S::npos);
    }
    x.healing=false;x.count=100;slot=0;
    grantFromBag(&x,&x,&x,1,"test");assert(x.count==100);
    slot=1;grantFromBag(&x,&x,&x,1,"test");assert(x.count==103);
    for(int n:{0,1000,2000000000,2100000000,INT_MAX-5,INT_MAX}){
        x.money=n;S msg=addMoney(&x);
        int delta=min(INT_MAX-n,10000);
        assert(x.money==n+delta);
        if(delta)assert(msg.find(to_string(delta))!=S::npos);
    }
    cout<<"field, movement, refund, capacity, money passed\n";
}
