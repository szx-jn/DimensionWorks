// Event wiring is intentionally left for the future; call global.awakenGearHeart(player) when ready.
const $DWGearHeartApi = Java.loadClass('dev.szx.dimensionworks.rpmlimit.GearHeartApi')

global.awakenGearHeart = player => $DWGearHeartApi.awaken(player)
