# Hardware facts

## Identity

| Fact | Value |
|---|---|
| Codename | `Frogger` |
| Marketing name | Nothing Phone (4a) |
| Model | `A069` |
| Products | `FroggerEEA`, `FroggerIND`, `FroggerJPN`, `FroggerTUR` |
| Build | `2609110959`, `BQ2A.250913.001-BP2A.250605.031.A3` |
| Fingerprint | `Nothing/Frogger/Frogger:16/BQ2A.250913.001-BP2A.250605.031.A3/2609110959:user/release-keys` |
| Bootloader | `02032-LANAI-1` |
| Baseband | `00099-MILOS_GEN_PACK-1` |
| Boot / vendor SPL | 2026-01-05 / 2026-04-05 |

The fingerprint must match a real Nothing build. An invented-but-consistent value
is worse than a stale one.

### The name the device shows

Every name another device or the user sees is `Nothing Phone (4a)`. The model
stays `A069`, as on stock: the fingerprint, Play and key attestation identify
the device by it.

| Where | Set by | Default without it |
|---|---|---|
| Settings > About phone > Device name | `def_device_name_simple` in `FroggerSettingsProviderOverlay` | `Build.MODEL` |
| Bluetooth | `bluetooth.device.default_name` in `system_ext.prop` | `ro.product.model` (`A069`) |
| USB product string | `vendor.usb.product_string` in `init.frogger.hw.rc` | stock: `VOLCANO-QRD` plus chip ID and serial |
| Hotspot SSID | `wifi_tether_configure_ssid_default` in `FroggerWifiOverlay`, then `_` and 4 random digits | `AndroidAP_` and 4 random digits |
| Wi-Fi Direct | `config_wifiP2pDeviceNamePrefix` in `FroggerWifiOverlay`, then 4 random characters | `Android_` and 4 random characters |

During wired Android Auto, a car shows the USB product string, and it shows the
Bluetooth name when it pairs. Stock sends `VOLCANO-QRD...` over USB and the
marketing name over Bluetooth. A Phone (3a) Pro owner reported wired Android
Auto failing while the car showed `VOLCANO-QRD`
(<https://nothing.community/d/29681>). It is not proven that the name caused
the failure.

**The device name and the Bluetooth name are kept after the first boot.**
SettingsProvider writes `DEVICE_NAME` once, and the Bluetooth stack saves its
name in `bt_config.conf`. A device that has booted an older build keeps the old
names. Set Settings > About phone > Device name once: that writes the device
name, the Bluetooth name and the hotspot SSID together.

## SoC

`ro.soc.model=SM7635`, `ro.board.platform=volcano`, soc_id 636,
`ro.product.cpu_info=7s Gen 4`, 8 GB RAM.

`ro.board.api_level=34` — the vendor partition is built at API 34 while the
system is Android 16.

## Display

```
Physical size     1224x2720
Physical density  480          (override 440)
uniqueId          local:4630947107087237506
```

Refresh rates 60 / 90 / 120 Hz, HDR max luminance 1600 nits, rounded corner
radius 162 px, centred punch-hole cutout at x≈612 y≈82 r≈34. Panel type
`Flexible_AMOLED`.

Panel is `nt37706a`, 120 Hz FHD+, in BOE and Visionox variants. The devicetree
default is `rm69220`; the bootloader selects the real panel by name at runtime,
so the default is not what matters.

Stock ships three candidate display configs. `4630947107087237506` is the one
this panel resolves to, and it is the only one carried.

## Fingerprint

Goodix optical UDFPS, `vendor/firmware/goodixfp64.*`.

```
udfpsBounds=Rect(509, 2382 - 715, 2588)
→ centre (612, 2485), radius 103
→ ro.vendor.fingerprint.sensor_location=612|2485|103
```

`dumpsys fingerprint` does not print the sensor location on this firmware, and
Nothing does not use AOSP's `config_udfpsProps`. The SystemUI service dump is the
only source without root.

## Orientation sensors

Nothing ships `android.sensor.screen_upward` (65538) and
`android.sensor.pocket_mode` (65539), both on-change and wake-up, computed in
the sensor hub and needing no permission. Nothing in this tree consumed them
before, so neither is documented anywhere.

**`screen_upward` is not a boolean.** It reports 0, 1 and 2; setting the phone
down on its face and lifting it again alternates **0 and 2**, while 1 appears
once at registration. Reading it as up-or-down therefore gets the common case
wrong in a way that still looks like the sensor working, which is why the flip
is treated as a trigger and gravity decides the direction.

`pocket_mode` reports two fields, `5.00, 89.00` at rest, so it is not a boolean
either and its meaning is still unread.

## Essential Button

`ai_key`, tlmm 71, active low, wake-capable, on the `gpio-keys` input device
alongside volume up. It emits `KEY_AI` (250), a Nothing addition to
`input-event-codes.h` — 249 and 250 are unassigned upstream.

Stock maps no keycode for it and reads the raw scancode in its own framework.
This tree maps it to `MACRO_1`; [essential-button.md](essential-button.md) has
the reason and everything built on top of it.

## Touchscreen

Focaltech, at
`/sys/devices/platform/soc/ac0000.qcom,qupv3_0_geni_se/a80000.spi/spi_master/spi0/spi0.0`.

Panel firmware `focaltech_ts_fw_boe.bin` / `focaltech_ts_fw_vxn.bin`.

## Glyph

Six white segments in a 6×1 column plus a red indicator, on an aw20036 at
`i2c-7` address `0x3a`, driven by `CONFIG_LEDS_AW20036_FROGGER`. Stock describes
the layout as `ro.vendor.glyph.channels=6`, `ro.vendor.glyph.row=6`,
`ro.vendor.glyph.column=1`.

All of it is reachable from `/sys/class/leds/aw20036_led/`, so no HAL and no
vendor service is involved. `init.frogger.rc` chowns the nodes to `system` and
`genfs_contexts` labels them `sysfs_leds`.

| Node | Write | Effect |
|---|---|---|
| `operating_mode` | `1` / `2` / `0` | active / stand-by / off |
| `frame_brightness` | six values, `0`–`255` | the white segments, index 0 at the top |
| `single_brightness` | `26 <0-255>` | the red indicator |

Brightness writes only reach the chip in `operating_mode 1`, and 20 of 255 is a
usable dim level.

**A pattern does not survive suspend, and the mode cannot be remembered across
one.** The driver powers the chip off on suspend and resumes it into stand-by,
clearing every brightness register on the way, so anything that caches the last
mode it wrote will skip the write it needs and put its frames into a chip that
is off. The symptom is an indicator that works until the phone first sleeps and
then never again, while anything that blinks or animates appears fine, because
its constant lit-to-dark cycling re-issues the mode for it.

`always_on` is the way out: the driver skips the power-off entirely while it is
set, so a long-lived indicator keeps its pattern. It is worth setting only while
something is showing, since it holds the chip up. Neither `init.frogger.rc` nor
`genfs_contexts` covered that node originally — it is `root:root` and plain
`sysfs` on a stock build.

**The red indicator is a seventh channel, not one of the six.** A six-value
`frame_brightness` write leaves it alone, because the driver latches the last
value written to register 26 and re-applies it on every frame. That is what lets
a recording indicator and a progress bar share the strip without arbitration.
Seven values drive all seven at once.

`frame_brightness` also accepts 36, 20, 11 and 5 values, for the other panels the
driver serves. **Driving all 36 changes nothing beyond the six squares and red**,
so those seven are the whole of what is addressable. Nothing describes each
square as holding nine individually controllable mini-LEDs; whatever that means
for the panel, they are ganged behind one channel here, and six steps plus a
fractional top segment is the real resolution.

The chip carries three pattern engines that breathe on their own once started,
which is the only way to blink without waking the machine. Neither is reachable
from userspace here. `vip_notification` runs one canned sequence whose timings
and channels the driver hardcodes — LEDs 0, 12 and 24, staggered — with no way
to pass a channel mask, and `genfs_contexts` labels that node plain `sysfs`
rather than `sysfs_leds`, so no app domain can write it. Driving the pattern
registers directly needs `reg`, which stays `root:root`. Anything blinking on a
chosen channel therefore costs a wake-up per transition, or a driver change.

## Camera sensors

| Slot | CCI | csiphy | Part | Peripherals | Focus | PDAF |
|---|---|---|---|---|---|---|
| cam-sensor0 | cci0 | 0 | S5KGN9 wide | eeprom, actuator, SOIS | AF | Type-2 PD |
| cam-sensor1 | cci0 | 1 | S5KKD1 front | eeprom | fixed | none |
| cam-sensor2 | cci1 | 3 | IMX355 ultrawide | eeprom | fixed | none |
| cam-sensor3 | cci1 | 2 | S5KJN5 tele | eeprom, actuator, OIS rails | AF | 2PD |

CCI nodes are `qcom,cci0@ac15000` and `qcom,cci1@ac16000`.

All four probe on this IND unit, tele included, and the framework exposes five
cameras, four of them back-facing. The tele acquires, starts and streams.

Stock ships the same node set for both board-ids, so the node set is kept as-is.

Framework mapping, from `dumpsys media.camera`:

| HAL device | Sensor | Focal |
|---|---|---|
| 0 | logical multi-camera, `physicalIds [2 4 3]` | 5.56 mm |
| 1 | front S5KKD1 | 2.68 mm |
| 2 | ultrawide IMX355 | 1.64 mm |
| 3 | tele S5KJN5 | 12.19 mm |
| 4 | wide S5KGN9 | 5.56 mm |

**PDAF type is declared in `vendor/lib64/camera/com.qti.sensormodule.<sensor>.bin`
and nowhere else** — not the devicetree, not `camxoverridesettings.txt`, not a
pdlib config. `strings` the bin: `PDConfigData` + `com.qti.stats.pdlib` +
`<sensor>_pdaf` present means PDAF, absent means none. The same trick reads
`actuatorDriver` and `SOISChipInfo`. Cheaper still, the session log prints the
capabilities directly at `camxsensornode.cpp:5666 ProcessSensorModeUpdate()`.

Two framework values mislead here:

- **`availableOpticalStabilization [0 1]` is reported by all five cameras**,
  including the fixed-focus ultrawide. It is a CamX blanket default, not
  evidence of OIS hardware.
- `minimumFocusDistance` is the discriminator: `10.0` on the two focusable
  sensors, `0.0` on the two fixed-focus ones.

### OIS

There is no `ois-src`, no `qcom,ois` and no `cam_ois` reference anywhere in the
devicetrees, so the Qualcomm OIS subdev is not in play on this device at all.

Nothing's **SOIS** (sensor-shift) is a separate path, and it sits on the
**wide**, not the tele:

| Fact | Value |
|---|---|
| Node | `qcom,cam-sensor0` |
| Rail | `SGM_LDO6` — `nt_sois-supply` is its only consumer |
| Voltage | requested 3004000 µV; the LDO reports 2988000, which is its step, not a fault |
| Control | `/dev/nt_cam_dev`, ioctl `NT_DEV_CONTROL_CMD` |
| Masks | `enableCameraSOISMask=0x9`, `SOISOptimizationEnable=0x9` |

The masks are indexed by sensor slot, so `0x9` selects slots 0 and 3 — but
`nt_sois-supply` exists on `qcom,cam-sensor0` only, so the driver sets
`ois_rgltr = NULL` for slot 3, logs a `CAM_WARN` and skips it. Only the wide is
ever sensor-shift powered. The OEM devicetree is identical here — slot 0 is the
sole `nt_sois-supply` consumer in both trees — so that is stock behaviour rather
than a porting gap. Our 6.6 driver does consume the property
(`cam_sensor_nothing.c` `of_property_read_bool`), so the skip is a real decision,
not an unread binding.

**The tele is not OIS-less**, despite having no sensor-shift rail. It carries
conventional OIS power:

| Supply | Rail | GPIO |
|---|---|---|
| `cam_v_custom1-supply` | `camera3_ois_enable_ldo`, fixed 1.8 V | tlmm 161 |
| `cam_v_custom2-supply` | `camera3_ois_vdd_ldo`, fixed 3.3 V | tlmm 146 |

Both are registered on device and read `disabled` with the camera closed. What
slot 3 lacks is Nothing's sensor-shift rail and an `ois-src` subdev.

Test **sensor-shift** SOIS on the main camera; testing the telephoto proves
nothing about that path.

Supplies come from two I2C LDO chips, **not** the PMIC:

| compatible | bus | rails |
|---|---|---|
| `nothing,sgm38120` | `qupv3_se7_i2c` | `SGM_LDO1..7` |
| `nothing,wr1241` | `qupv3_se7_i2c`, `qupv3_se1_i2c` | `WR_LDO1..4`, `WR_LDO*_UW` |

Module blobs are prefixed `frogger_`. Post-processing is Morpho EIS and ArcSoft.

## Media

`ro.media.xml_variant.codecs=_volcano_v0`, so
`media_profiles_volcano_v0_Base.xml` is the loaded profile and the
`extract-files.py` codec fixup targets `media_codecs_volcano_v0.xml`. On Frogger
the v0 and v1 Base profiles are byte-identical, but v0 is the one referenced.

## SKUs

| SKU | build prop | odm permissions | NFC |
|---|---|---|---|
| EEA | yes | yes | yes |
| IND | yes | **no** | **no** |
| JPN | yes | yes | yes + eSE + eUICC |
| TUR | yes | yes | yes |
| ROW | **no** | yes | yes |

`ROW` has permissions and a vintf manifest but no `build_ROW.prop`; `IND` is the
inverse. Both asymmetries are reproduced from stock.

## NFC

Chip is **ST54L** (`CONFIG_NFC_SE_STM_GPIO`). Config files are
`libnfc-hal-st.conf`, `libnfc-hal-st-st54l-felica.conf`, `st54l_conf.txt`,
`st54l_conf_felica.txt`, `st54l_fw.bin`.

NFC is SKU-gated through odm feature permissions rather than per-SKU vintf
manifests: LineageOS builds the HAL from `hardware/st/nfc`, whose soong module
installs its own vintf fragment declaring `INfc/default` unconditionally, so a
per-SKU manifest would double-declare it. `ODM_MANIFEST_SKUS := JPN` covers the
eSE alone.

The IND variant has no NFC hardware — no `android.hardware.nfc*` feature, no
`/dev/nq-nci`, no NFC HAL binary, and `vendor.nfc.config_file_name` unset.
