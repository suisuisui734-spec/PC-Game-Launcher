#include "pcgame/runtime_chain.hpp"
#include "pcgame/deployment.hpp"
#include <sys/stat.h>
namespace pcgame {
namespace {
bool executable(const std::string& p) {
 struct stat st{};
 return !p.empty() && stat(p.c_str(),&st)==0 && S_ISREG(st.st_mode) &&
  (st.st_mode&(S_IXUSR|S_IXGRP|S_IXOTH));
}
bool directory(const std::string& p) {
 struct stat st{}; return !p.empty() && stat(p.c_str(),&st)==0 && S_ISDIR(st.st_mode);
}
bool guest_path(const std::string& p) {
 if(p.size()<2 || p.front()!='/' || p.find('\\')!=std::string::npos || p.find(':')!=std::string::npos) return false;
 return safe_relative_path(p.substr(1));
}
bool under_pcgame(const std::string& p) { return p.rfind("/pcgame/",0)==0 && guest_path(p); }
void require(bool ok,const char* name,RuntimePreflight& out) { if(!ok) out.missing.emplace_back(name); }
}
RuntimePreflight inspect_runtime_chain(const RuntimePaths& p) {
 RuntimePreflight out;
 require(directory(p.app_root),"app-private PC Game directory",out);
 require(directory(p.rootfs),"Linux rootfs",out);
 require(executable(p.proot),"Android ARM64 PRoot executable",out);
 require(guest_path(p.box64_guest) && executable(p.rootfs+p.box64_guest),"Box64 guest executable in rootfs",out);
 require(guest_path(p.wine_guest) && executable(p.rootfs+p.wine_guest),"Wine executable in rootfs",out);
 require(under_pcgame(p.prefix_guest) && directory(p.app_root+p.prefix_guest.substr(7)),"Wine prefix directory",out);
 require(under_pcgame(p.executable_guest) && executable(p.app_root+p.executable_guest.substr(7)),"Windows game executable",out);
 require(under_pcgame(p.working_directory_guest) && directory(p.host_working_directory),"game working directory",out);
 out.ready=out.missing.empty();
 out.summary=out.ready
  ? "Required files exist. Runtime ABI, prefix validity, PRoot behavior and game startup are not yet proven."
  : "Runtime chain is incomplete; missing: ";
 for(std::size_t i=0;i<out.missing.size();++i) { if(i) out.summary+=", "; out.summary+=out.missing[i]; }
 return out;
}
std::vector<std::string> build_runtime_argv(const RuntimePaths& p) {
 return {p.proot,"-r",p.rootfs,"-b","/dev","-b","/proc","-b","/sys",
  "-b",p.app_root+":/pcgame","-w",p.working_directory_guest,"-0",
  p.box64_guest,p.wine_guest,p.executable_guest};
}
}
