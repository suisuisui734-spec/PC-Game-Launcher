#include "pcgame/deployment.hpp"
#include "pcgame/runtime_plan.hpp"
#include <cassert>
int main(){
 assert(pcgame::safe_relative_path("bin/wine"));
 assert(!pcgame::safe_relative_path("../escape"));
 pcgame::RuntimeConfig c;
 assert(!pcgame::make_launch_plan(c).ready);
}
