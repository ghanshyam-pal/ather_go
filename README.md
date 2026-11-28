# Ride Glance

Turn-by-turn navigation on your Ather dash, powered by Google Maps.

Ride Glance is an Android app that reads the Google Maps navigation notification on your phone and republishes it as an Android **media session**. The Ather dash already knows how to display media info over Bluetooth, so your next turn, distance and ETA show up on the scooter's screen without any official navigation support.

> Formerly known as **Ather Go**.

## Supported scooters

- Ather Rizta S
- Ather 450S

Other Ather models that show phone media info on the dash may work, but they are untested.

## How it works

1. You start navigation in Google Maps as usual.
2. Ride Glance listens to the Google Maps navigation notification through Android's notification access.
3. It extracts the turn instruction, distance to the turn and ETA.
4. It publishes that data as media metadata (track title, artist, album) through a `MediaSession`.
5. The scooter dash, connected over Bluetooth, shows it as the "now playing" info.

No audio is played. The media session only carries text.

```
Google Maps notification
        |
        v
NotificationListenerService  -->  parse instruction / distance / ETA
        |
        v
MediaSession metadata
        |
        v
Bluetooth  -->  Ather dash
```

## Requirements

- Android phone (Android 8.0 or newer recommended)
- Google Maps installed
- Ather Rizta S or 450S, paired with the phone over Bluetooth
- Ather app installed and connected to the scooter

## Setup

1. Install the Ride Glance APK.
2. Open the app and grant **Notification access** when prompted (Settings > Notifications > Device & app notifications).
3. Disable battery optimisation for Ride Glance so Android doesn't kill it during a ride.
4. Pair your phone with the scooter if you haven't already.
5. Start navigation in Google Maps.
6. Check the dash. Navigation info should appear in the media area.

## Build from source

```bash
git clone https://github.com/<your-username>/<repo-name>.git
cd <repo-name>
./gradlew assembleDebug
```

The APK will be at `app/build/outputs/apk/debug/app-debug.apk`.

## Permissions

| Permission | Why it is needed |
|---|---|
| Notification access | To read the Google Maps navigation notification |
| Foreground service | To keep the media session alive while riding |
| Bluetooth (if requested by your Android version) | To work with the scooter connection |

Ride Glance does not collect, store or upload any data. Everything is processed on the device.

## Troubleshooting

**Nothing shows on the dash**
- Confirm notification access is enabled for Ride Glance.
- Make sure Google Maps navigation is actually running (the notification must be visible).
- Reconnect Bluetooth between the phone and the scooter.

**Info stops updating mid-ride**
- Turn off battery optimisation for Ride Glance.
- Keep the app allowed to run in the background (some phone brands need an extra "autostart" setting).

**Text is cut off**
- The dash has limited space, so long street names may be truncated.

## Limitations

- Depends on the format of the Google Maps notification. A Maps update can break parsing.
- The dash decides how media text is laid out, so the look is not customisable.
- Unofficial: behaviour may change with Ather firmware updates.

## Contributing

Issues and pull requests are welcome. If Maps changes its notification format, please open an issue with a screenshot of the notification and your Maps version.

## Disclaimer

Ride Glance is an independent project. It is not affiliated with, endorsed by or supported by Ather Energy or Google. Ather, Rizta, 450S and Google Maps are trademarks of their respective owners.

Don't interact with your phone while riding. Set your route before you start.

## License

Released under the license in the [LICENSE](LICENSE) file.
