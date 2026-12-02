#pragma once
#include <string>
namespace pcgame {
struct PayloadManifest { std::string component,version,abi,entrypoint,sha256; };
bool safe_relative_path(const std::string&);
bool validate_manifest(const PayloadManifest&,const std::string& expected_abi);
}
