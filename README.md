![KIMA, hands-free scrolling for Android](docs/kima-banner.png)

Tilt your head to scroll. KIMA takes its name from **kinematics**, the study of motion.

## Why I built KIMA

I started KIMA in spring 2026 at **Bellevue Big Picture School** for my **Freedom Project**, a month-long chance to follow an interest outside my internship and make something I could show at Family Night. I wanted to learn computer vision. Could I scroll a page without touching it?

I'd worked with FRC PathPlanner the year before. A robot follows a known route, but a camera sees you move differently every time. That's why KIMA measures your resting head position first and gives you a floating button to pause whenever you need to tap or type.

## How I built it

Android Studio was new to me. I used my OneNote work log to keep track of camera permission bugs and set one goal at a time, like getting a swipe to fire reliably. I later rebuilt KIMA on my MacBook and tested it on my Pixel 6.

CameraX reads frames from your front camera, ML Kit measures your head tilt, and Android's Accessibility Service sends the swipe once you've moved far enough. Camera frames stay on your phone. KIMA doesn't save them or ask for internet access.

## Try it

You'll need Android 7.0 or later and a front camera.

### Enable head tracking

KIMA uses Android's accessibility service to perform scroll swipes. Turn it on before starting a session:

1. Open KIMA and tap **Accessibility settings** at the bottom of the screen. The **Set up KIMA** button opens the same settings page.
<img src="docs/screenshots/kima-accessibility-home.png" width="320" alt="KIMA home screen with Accessibility settings highlighted">
2. Under **Downloaded apps**, tap **KIMA**.
<img src="docs/screenshots/android-accessibility-app-list.png" width="320" alt="Android Accessibility settings with KIMA highlighted">
3. Turn on **Use KIMA**.
<img src="docs/screenshots/kima-accessibility-toggle.png" width="320" alt="KIMA accessibility settings with the Use KIMA switch highlighted">
4. Review Android's accessibility warning and tap **Allow**.
<img src="docs/screenshots/android-accessibility-allow.png" width="320" alt="Android confirmation dialog with Allow highlighted">
5. Return to KIMA and enjoy using the app

## Resources I used

- George Berkowski's book taught me to start with a minimum viable product. I used that idea to keep KIMA focused on getting one gesture to work. [*How to Build a Billion Dollar App*](https://books.apple.com/us/audiobook/how-to-build-a-billion-dollar-app/id1439864838)
- The documentary made me think more about when you'd actually use the app. It didn't answer my camera setup questions. [*App: The Human Story*](https://appdocumentary.com/)
- I used the Android and ML Kit guides for camera frames, head angles, and swipes. Android's 16 KB guide helped when I ran into an APK compatibility warning. [CameraX](https://developer.android.com/media/camera/camerax/analyze) | [ML Kit](https://developers.google.com/ml-kit/vision/face-detection/android) | [AccessibilityService](https://developer.android.com/reference/android/accessibilityservice/AccessibilityService) | [16 KB support](https://developer.android.com/guide/practices/page-sizes)

## Build it

Use Android SDK Platform 36 and JDK 25. Run this from the project directory.

```sh
./gradlew assembleDebug
```

The APK is in `app/build/outputs/apk/debug/`.

---

## License

KIMA's original source code is available under the [MIT License](LICENSE).
