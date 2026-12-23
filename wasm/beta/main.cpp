#include <emscripten.h>
#include <SDL3/SDL.h>
#include <wpi/hal/HAL.h>
#include <wpi/hal/Main.h>
#include <wpi/hal/Ports.h>
#include <wpi/hal/simulation/AnalogInData.h>
#include <wpi/hal/simulation/DIOData.h>
#include <wpi/hal/simulation/DriverStationData.h>
#include <wpi/hal/simulation/MockHooks.h>
#include <wpi/hal/simulation/PWMData.h>
#include <wpi/hal/simulation/QuadratureEncoderData.h>
#include <wpi/hal/simulation/SystemcoreData.h>
#include <bit>
#include <deque>
#include <string>
#include <wpi/nt/NetworkTableInstance.hpp>

extern "C" int HALSIM_InitExtension();
static double awakeUntil;
static bool applyingRemote;

// Send only input values changed in the GUI. A remote setter also calls
// the local HAL callbacks synchronously, so suppress that path.
struct InputBinding {
  const char* type;
  const char* key;
  int index;
};

static void inputChanged(const char*, void* param, const HAL_Value* value) {
  if (applyingRemote) return;
  auto& binding = *static_cast<InputBinding*>(param);
  double v;
  switch (value->type) {
    case HAL_BOOLEAN: v = value->data.v_boolean; break;
    case HAL_DOUBLE: v = value->data.v_double; break;
    case HAL_INT: v = value->data.v_int; break;
    default: return;
  }
  EM_ASM({
    if (!Module.hal || Module.hal.readyState !== 1) return;
    Module.hal.send(JSON.stringify({
      type: UTF8ToString($0), device: $1 < 0 ? "" : String($1),
      data: { [UTF8ToString($2)]: $4 ? Boolean($3) : $3 }
    }));
  }, binding.type, binding.index, binding.key, v, value->type == HAL_BOOLEAN);
}

static void bindInputs() {
  // HAL owns these callback pointers for the lifetime of the module.
  static std::deque<InputBinding> inputs;
  for (int i = 0; i < HAL_GetNumDigitalChannels(); ++i) {
    auto& b = inputs.emplace_back("DIO", "<>value", i);
    HALSIM_RegisterDIOValueCallback(i, inputChanged, &b, false);
  }
  for (int i = 0; i < HAL_GetNumAnalogInputs(); ++i) {
    auto& b = inputs.emplace_back("AI", ">voltage", i);
    HALSIM_RegisterAnalogInVoltageCallback(i, inputChanged, &b, false);
  }
  for (int i = 0; i < HAL_GetNumQuadratureEncoders(); ++i) {
    auto& count = inputs.emplace_back("Encoder", ">count", i);
    auto& rate = inputs.emplace_back("Encoder", ">rate", i);
    HALSIM_RegisterQuadratureEncoderCountCallback(i, inputChanged, &count, false);
    HALSIM_RegisterQuadratureEncoderRateCallback(i, inputChanged, &rate, false);
  }
  auto& voltage = inputs.emplace_back("Systemcore", ">vin_voltage", -1);
  auto& current = inputs.emplace_back("Systemcore", ">3v3_current", -1);
  auto& active = inputs.emplace_back("Systemcore", ">3v3_active", -1);
  auto& faults = inputs.emplace_back("Systemcore", ">3v3_faults", -1);
  HALSIM_RegisterSystemcoreVInVoltageCallback(inputChanged, &voltage, false);
  HALSIM_RegisterSystemcoreUserCurrent3V3Callback(inputChanged, &current, false);
  HALSIM_RegisterSystemcoreUserActive3V3Callback(inputChanged, &active, false);
  HALSIM_RegisterSystemcoreUserFaults3V3Callback(inputChanged, &faults, false);
}
extern "C" EMSCRIPTEN_KEEPALIVE void websim_wake(int ms) {
  awakeUntil = std::max(awakeUntil, emscripten_get_now() + ms);
}
extern "C" bool websim_draw() {
  static double next;
  double now = emscripten_get_now();
  if (now < next && now > awakeUntil) return false;
  next = now + (HALSIM_GetDriverStationDsAttached() ? 16 : 95);
  return true;
}

static void sendData(const char*, void*, const HAL_Value*) {
  if (!EM_ASM_INT({return Module.hal && Module.hal.readyState === 1;})) return;
  for (int i = 0; i < HAL_MAX_JOYSTICKS; ++i) {
    HAL_JoystickAxes axes{};
    HAL_JoystickButtons buttons{};
    HAL_JoystickPOVs povs{};
    HALSIM_GetJoystickAxes(i, &axes);
    HALSIM_GetJoystickButtons(i, &buttons);
    HALSIM_GetJoystickPOVs(i, &povs);
    EM_ASM({
      const data = ({
        ">axes": Array.from(HEAPF32.subarray($1 >> 2, ($1 >> 2) + $2)),
        ">buttons": Array.from({length:$4}, (_,j) => !!(HEAPU8[$3 + (j >> 3)] & (1 << (j & 7)))),
        ">povs": Array.from(HEAPU8.subarray($5, $5 + $6))
      });
      const msg = JSON.stringify({type:"Joystick", device:String($0), data});
      if (Module.lastStick[$0] !== msg) {
        Module.hal.send(msg);
        Module.lastStick[$0] = msg;
      }
    }, i, axes.axes, std::bit_width(axes.available), &buttons.buttons,
       std::bit_width(buttons.available), povs.povs, std::bit_width(povs.available));
  }
  HAL_GameData game{};
  HALSIM_GetGameData(&game);
  auto op = std::to_string(HALSIM_GetDriverStationOpMode());
  EM_ASM({
    const stations = (["unknown","red1","red2","red3","blue1","blue2","blue3"]);
    Module.hal.send(JSON.stringify({type:"DriverStation",device:"",data:{
      ">enabled": !!$0, ">robotMode": $1, ">opMode": UTF8ToString($2),
      ">estop": !!$3, ">fms": !!$4, ">ds": !!$5, ">station": stations[$6],
      ">match_time": $7, ">game_data": UTF8ToString($8), ">new_data": true
    }}));
  }, HALSIM_GetDriverStationEnabled(), HALSIM_GetDriverStationRobotMode(), op.c_str(),
     HALSIM_GetDriverStationEStop(), HALSIM_GetDriverStationFmsAttached(),
     HALSIM_GetDriverStationDsAttached(), HALSIM_GetDriverStationAllianceStationId(),
     HALSIM_GetDriverStationMatchTime(), game.gameData);
}

extern "C" EMSCRIPTEN_KEEPALIVE void websim_field(int device, int field, double value) {
  applyingRemote = true;
  switch (field) {
    case 12: HALSIM_SetProgramStarted(value); break;
    case 13: HALSIM_SetSystemcoreVInVoltage(value); break;
    case 14: HALSIM_SetSystemcoreUserCurrent3V3(value); break;
    case 15: HALSIM_SetSystemcoreUserActive3V3(value); break;
    case 16: HALSIM_SetSystemcoreUserFaults3V3(value); break;
    case 0: HALSIM_SetDIOInitialized(device, value); break;
    case 1: HALSIM_SetDIOIsInput(device, value); break;
    case 2: HALSIM_SetDIOValue(device, value); break;
    case 3: HALSIM_SetPWMInitialized(device, value); break;
    case 4: HALSIM_SetPWMPulseMicrosecond(device, value); break;
    case 5: HALSIM_SetPWMOutputPeriod(device, value); break;
    case 6: HALSIM_SetAnalogInInitialized(device, value); break;
    case 7: HALSIM_SetAnalogInVoltage(device, value); break;
    case 8: HALSIM_SetQuadratureEncoderInitialized(device, value); break;
    case 9: HALSIM_SetQuadratureEncoderCount(device, value); break;
    case 10: HALSIM_SetQuadratureEncoderRate(device, value); break;
    case 11: HALSIM_SetQuadratureEncoderReverseDirection(device, value); break;
  }
  applyingRemote = false;
}

extern "C" EMSCRIPTEN_KEEPALIVE void websim_disable() {
  HALSIM_SetDriverStationEnabled(false);
  HALSIM_SetDriverStationDsAttached(false);
  sendData(nullptr, nullptr, nullptr);
}

EM_JS(void, connectHal, (int dio, int pwm, int analog, int encoder), {
  const mappings = {
    DIO:[dio,0,"<init","<input","<>value"],
    PWM:[pwm,3,"<init","<raw","<output_period"],
    AI:[analog,6,"<init",">voltage"],
    Encoder:[encoder,8,"<init",">count",">rate","<reverse_direction"],
    Systemcore:[1,13,">vin_voltage",">3v3_current",">3v3_active",">3v3_faults"]
  };
  function connect() {
    const socket = Module.hal = new WebSocket(Module.halUrl);
    Module.lastStick = [];
    socket.onclose = () => {
      _websim_field(0, 12, 0);
      _websim_disable();
      setTimeout(connect,1000);
    };
    socket.onmessage = event => {
      for (const msg of JSON.parse(event.data)) {
        if (msg.type === "DriverStation") _websim_field(0, 12, 1);
        const map = mappings[msg.type], device = Number(msg.device);
        if (!Array.isArray(map) || !Number.isInteger(device) || device < 0 || device >= map[0]) continue;
        for (let i = 2; i < map.length; i++) {
          const v = Number(msg.data[map[i]]);
          if (Number.isFinite(v)) _websim_field(device, map[1] + i - 2, v);
        }
      }
    };
  }
  connect();
  window.addEventListener("blur", () => _websim_disable());
  window.addEventListener("gamepaddisconnected", () => _websim_disable());
  document.addEventListener("visibilitychange", () => {
    if (document.hidden) _websim_disable();
  });
});

int main() {
  SDL_SetHint(SDL_HINT_EMSCRIPTEN_CANVAS_SELECTOR, "#simgui-canvas");
  if (!HAL_Initialize()) return 1;
  auto nt = wpi::nt::NetworkTableInstance::GetDefault();
  nt.StartClient("websim");
  nt.SetServer("localhost", 5810);
  if (HALSIM_InitExtension() != 0) return 2;
  bindInputs();
  connectHal(HAL_GetNumDigitalChannels(), HAL_GetNumPWMChannels(),
             HAL_GetNumAnalogInputs(), HAL_GetNumQuadratureEncoders());
  HALSIM_RegisterDriverStationNewDataCallback(sendData, nullptr, false);
  // The GUI stops producing new-data events on detach. Flush the final
  // disabled state even when the frame loop is about to stop.
  HALSIM_RegisterDriverStationDsAttachedCallback(
      [](const char*, void*, const HAL_Value* value) {
        if (!value->data.v_boolean) sendData(nullptr, nullptr, nullptr);
      }, nullptr, false);
  EM_ASM({ if (Module["onSimGuiReady"]) Module["onSimGuiReady"](); });
  HAL_RunMain();
}
