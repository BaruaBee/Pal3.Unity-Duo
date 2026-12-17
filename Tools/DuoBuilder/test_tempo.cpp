// Host-only regression test of the actual Duo speed override with a fake Unity clock.
#include <cassert>
#include <cstring>
#include <initializer_list>
using P=void*;
static int writes;
static float setting, now;
static P clockClass=&now;
static P cls(P value){return value;}
static int sizeOf(P value){return value?4:0;}
static P object_unbox(P value){return value;}
static P field(P game,const char* key){
    assert(std::strcmp(key,"_gameSettings")==0);
    return game;
}
static P call(P settings,const char* key){
    assert(std::strcmp(key,"get_GameSpeed")==0);
    return settings;
}
static P invoke(P klass,P,const char* key,std::initializer_list<P> args={}){
    assert(klass==clockClass);
    if(std::strcmp(key,"get_timeScale")==0)return &now;
    assert(std::strcmp(key,"set_timeScale")==0 && args.size()==1);
    now=*static_cast<float*>(*args.begin());
    writes++;
    return nullptr;
}
#include "../../DuoShared/BattleTempo.h"

int main(){
    for(float global:{1.f,1.2f,1.5f,2.f}){
        setting=now=global;
        writes=0;
        tempo(&setting,1);assert(now==global && !writes);
        tempo(&setting,2);assert(now==2.f);
        tempo(&setting,3);assert(now==3.f);
        int count=writes;
        tempo(&setting,3);assert(writes==count);
        now=0.f;tempo(&setting,1);assert(now==0.f);
        now=3.f;tempo(&setting,1);assert(now==global);
        tempo(&setting,3);
        setting=now=1.2f;tempo(&setting,3);assert(now==3.f);
        tempo(&setting,1);assert(now==1.2f);
        now=.5f;tempo(&setting,3);assert(now==.5f);
        now=setting;tempo(&setting,3);tempo(nullptr,1);
        now=1.f;tempo(&setting,1);assert(now==1.f);
    }
}
