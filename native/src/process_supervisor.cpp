#include "pcgame/process_supervisor.hpp"
#include <cerrno>
#include <cstring>
#include <map>
#include <string>
#include <vector>
#if defined(__ANDROID__) || defined(__linux__)
#include <fcntl.h>
#include <sys/types.h>
#include <unistd.h>
extern char **environ;
#endif
namespace pcgame {
SpawnResult spawn_runtime_chain(const RuntimePaths& paths) {
 const auto preflight=inspect_runtime_chain(paths);
 if(!preflight.ready) return {false,-1,0,preflight.summary};
#if defined(__ANDROID__) || defined(__linux__)
 auto args=build_runtime_argv(paths);
 std::vector<char*> argv; argv.reserve(args.size()+1);
 for(auto& arg:args) argv.push_back(arg.data());
 argv.push_back(nullptr);

 std::map<std::string,std::string> env;
 for(char** item=environ; item && *item; ++item) {
  std::string entry(*item); const auto pos=entry.find('=');
  if(pos!=std::string::npos) env[entry.substr(0,pos)]=entry.substr(pos+1);
 }
 env["WINEPREFIX"]=paths.prefix_guest;
 env["HOME"]="/pcgame/home";
 env["BOX64_LD_LIBRARY_PATH"]="/lib:/usr/lib:/lib/aarch64-linux-gnu:/usr/lib/aarch64-linux-gnu";
 std::vector<std::string> envStrings; envStrings.reserve(env.size());
 std::vector<char*> envp; envp.reserve(env.size()+1);
 for(const auto& item:env) envStrings.push_back(item.first+"="+item.second);
 for(auto& item:envStrings) envp.push_back(item.data());
 envp.push_back(nullptr);

 const int cwd=open(paths.host_working_directory.c_str(),O_RDONLY
#ifdef O_DIRECTORY
 | O_DIRECTORY
#endif
 );
 if(cwd<0) return {false,-1,errno,std::string("open working directory failed: ")+std::strerror(errno)};
 const pid_t pid=fork();
 if(pid<0) { const int e=errno; close(cwd); return {false,-1,e,std::string("fork failed: ")+std::strerror(e)}; }
 if(pid==0) {
  if(fchdir(cwd)!=0) _exit(125);
  close(cwd);
  execve(paths.proot.c_str(),argv.data(),envp.data());
  _exit(errno>0 && errno<126 ? errno : 126);
 }
 close(cwd);
 return {true,static_cast<int>(pid),0,"Child process created; monitor its exit status to confirm PRoot and Wine startup."};
#else
 return {false,-1,0,"Process execution is supported only on Linux/Android builds."};
#endif
}
}
