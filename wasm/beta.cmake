set(CMAKE_CXX_STANDARD 23)
include("${R}/cmake/modules/GenResources.cmake")
generate_resources("${R}/fields/src/main/native/resources/org/wpilib/fields"
  "${CMAKE_CURRENT_BINARY_DIR}/fields" FIELDS wpi::fields resources *.json *.png *.jpg)
file(GLOB gui
  "${IM}/imgui/cpp/*.cpp" "${IM}/imgui/cpp/misc/cpp/*.cpp"
  "${IM}/implot/cpp/*.cpp" "${IM}/generated/fonts/src/*.cpp"
  "${IM}/imgui/cpp/backends/imgui_impl_sdl*3.cpp" "${IM}/stb/cpp/stb_image.cpp")
list(FILTER gui EXCLUDE REGEX "_demo\\.cpp$")
file(GLOB third "${R}/wpiutil/src/main/native/thirdparty/*/src"
                "${R}/wpiutil/src/main/native/thirdparty/*/cpp")
file(GLOB includes "${R}/wpiutil/src/main/native/thirdparty/*/include"
  "${R}/wpimath/src/main/native/thirdparty/*/include")
foreach(mod wpiutil wpimath wpinet ntcore hal datalog wpigui fields simulation/halsim_gui)
  list(APPEND includes "${R}/${mod}/src/main/native/include" "${R}/${mod}/src/generated/main/native/include")
endforeach()
websim_glob(libs ${third} "${R}/wpiutil/src/main/native/cpp" "${R}/wpiutil/src/main/native/unix"
  "${R}/fields/src/main/native/cpp" "${R}/fields/src/generated/main/native/cpp"
  "${R}/wpimath/src/main/native/cpp/geometry" "${R}/wpimath/src/generated/main/native/cpp/wpi/math/protobuf"
  "${R}/hal/src/main/native/sim" "${R}/hal/src/main/native/cpp"
  "${R}/ntcore/src/main/native/cpp" "${R}/ntcore/src/generated/main/native/cpp"
  "${R}/glass/src/lib/native/cpp" "${R}/glass/src/lib/native/thirdparty/mrccomm/src"
  "${R}/glass/src/libnt/native/cpp" "${R}/simulation/halsim_gui/src/main/native/cpp"
  "${R}/wpigui/src/main/native/cpp")
list(FILTER libs EXCLUDE REGEX "/(mrclib|server)/|/(Ellipse2d|NetworkServer|WebSocketConnection|ntcore_test)\\.cpp$")
add_executable(simgui ${gui} ${libs} ${resources}
  "${R}/wpimath/src/main/native/cpp/util/MathShared.cpp"
  "${R}/datalog/src/main/native/cpp/DataLog.cpp"
  "${CMAKE_CURRENT_SOURCE_DIR}/beta/main.cpp")
target_include_directories(simgui PRIVATE ${includes}
  "${R}/wpimath/src/generated/main/native/cpp" "${R}/ntcore/src/main/native/cpp"
  "${R}/hal/src/main/native/sim" "${R}/glass/src/lib/native/include"
  "${R}/glass/src/lib/native/thirdparty/mrccomm/include" "${R}/glass/src/libnt/native/include"
  "${R}/simulation/halsim_gui/src/main/native/cpp"
  "${IM}/imgui/include" "${IM}/imgui/include/misc/cpp" "${IM}/imgui/include/backends"
  "${IM}/implot/include" "${IM}/generated/fonts/include" "${IM}/stb/include")
target_compile_options(simgui PRIVATE -w --use-port=sdl3)
target_link_options(simgui PRIVATE --use-port=sdl3 -lwebsocket.js -Wl,--error-limit=0
  -sMIN_WEBGL_VERSION=2 -sMAX_WEBGL_VERSION=2 -sALLOW_MEMORY_GROWTH=1
  -sINITIAL_MEMORY=67108864 -sSTACK_SIZE=1048576 -sMODULARIZE=1 -sEXPORT_ES6=1
  -sEXPORT_NAME=createSimGui -sENVIRONMENT=web -sFILESYSTEM=1
  -sEXPORTED_RUNTIME_METHODS=FS,ccall,stringToNewUTF8,UTF8ToString
  -sEXPORTED_FUNCTIONS=_main,_malloc,_free)
