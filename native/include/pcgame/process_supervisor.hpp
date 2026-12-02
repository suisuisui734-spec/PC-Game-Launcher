#pragma once
#include "pcgame/runtime_chain.hpp"
#include <string>
namespace pcgame {
struct SpawnResult { bool started=false; int process_id=-1; int error_number=0; std::string message; };
SpawnResult spawn_runtime_chain(const RuntimePaths&);
}
