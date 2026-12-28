# What HilariOS can see, and what it does with it

Neither of the two apps has the internet permission. Android itself then refuses every connection, whatever the code says. There are no accounts, no statistics and no crash reports.

| It may | For | Is kept |
|---|---|---|
| Read notifications (`Notices`) | red badges, messages, calls, alarms, timers and music in the island. Title, text and sender are read while the island shows them, **also those of apps you have locked**. Android hands it silent ones too, because clocks keep their running timers there: of those only a countdown's end is used | nothing |
| Look up contacts (`People`) | the search, while you type | nothing |
| Be an accessibility service (`Gestures`) | the swipes from the edges, going home and back, the volume keys. It is **not** allowed to read the screen (`canRetrieveWindowContent="false"`). Android hands it every key of a keyboard first; only volume up and down mean anything to it | nothing |
| Take pictures of the app in front | the cards of the switcher and the motion home. Of locked apps only a blurred copy exists | in memory, until the card goes |
| Draw over other apps | those motions | |
| Change protected settings | hiding the three buttons of HyperOS and Android's own message pop-ups, as long as HilariOS replaces them; battery saver, Night Shift, location and NFC when you press their button; a tiny second screen during calls if the ear sensor of the phone is broken | |
| Change system settings, Do Not Disturb, a timer in the Clock | brightness, rotation lock, hotspot, Auto-Lock, silence, when you press them | when Do Not Disturb should end |
| See the names of Wi-Fi networks | the Wi-Fi menu, while it is open | nothing |
| Set the wallpaper | when you choose one in the gallery. A photo comes from Android's own picker, which hands over that one picture | your wallpaper |
| HilariOS Radio, the helper | Wi-Fi and Bluetooth, which Android only lets older apps switch. It answers nobody but HilariOS. When HilariOS is removed, it switches Android's message pop-ups on again | nothing |

On the phone, in the app's own storage: the arrangement of your icons and of the Control Centre, icon styles, finished icons, how often you open which app (for the suggestions in the search and the library), which apps turned out to be locked, and the wallpaper. `./install.sh remove` deletes all of it.

The log of the phone (`adb logcat -s HilariOS`) never contains messages, names or what you typed. It can contain the package names of apps: look through a log before you post it.

If you change what one of these is used for, change this page in the same commit.
