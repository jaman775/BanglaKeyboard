# বাংলা কীবোর্ড (v0.2)

Android-এর জন্য বাংলা কীবোর্ড (Kotlin, `InputMethodService`)। ইন্টারনেট পারমিশন নেই; একমাত্র পারমিশন ভাইব্রেশন (VIBRATE)।
ফিচারের পূর্ণ অবস্থা: **FEATURES.md**। গোপনীয়তা নীতির টেমপ্লেট: **PRIVACY.md**।

## চালানোর ধাপ
1. Android Studio (Ladybug বা নতুন) দিয়ে ফোল্ডারটি **Open** করুন, Gradle Sync হতে দিন (wrapper jar নেই; Studio নিজে ডাউনলোড করবে)।
2. ফোনে/এমুলেটরে Run করুন।
3. অ্যাপ খুলে "কীবোর্ড চালু করুন" → অন করুন, তারপর "এই কীবোর্ড বেছে নিন"।
4. টেস্ট বক্সে টাইপ করুন। কীবোর্ডের বাম-উপরের **⋯** চাপলে ক্লিপবোর্ড, ইমোজি, এডিট, টেক্সট টুলস, ফ্রেজ, ভয়েস, একহাত, ইনকগনিটো ও সেটিংস পাবেন।

## ফোল্ডার কাঠামো (java/…/banglakeyboard)
| ফাইল | কাজ |
|---|---|
| BanglaIME.kt | মূল সার্ভিস: কী হ্যান্ডলিং, কম্পোজিং, সাজেশন, প্যানেল, টুলস |
| KeyboardView.kt | নিজে আঁকা কী-ভিউ, লং-প্রেস, স্পেস সোয়াইপ, থিম/ব্যাকগ্রাউন্ড |
| PanelView.kt | ইমোজি/ক্লিপবোর্ড/এডিট/টুলসের সাধারণ প্যানেল |
| Layouts.kt | ফোনেটিক, বিজয়-স্টাইল, ইংরেজি ও সিম্বল লেআউট |
| PhoneticEngine.kt | রোমান → বাংলা (মূল ইঞ্জিন) |
| SuggestionEngine.kt | সাজেশন, fuzzy, বাইগ্রাম, Banglish ওভাররাইড, ইমোজি কীওয়ার্ড |
| TextTools.kt | সংখ্যা, ফন্ট, সাধু→চলিত, ক্যালকুলেটর, বাংলা পঞ্জিকা |
| ClipboardStore.kt, EmojiData.kt | ক্লিপবোর্ড ও ইমোজি ডেটা |
| VoiceActivity.kt | ভয়েস টাইপিং (সিস্টেম স্পিচ সার্ভিস) |
| SettingsActivity.kt, BackupManager.kt, Prefs.kt, Palette.kt | সেটিংস, ব্যাকআপ, থিম |

`assets/`: words_bn.dict (কম্প্যাক্ট ডিকশনারি, নিচে দেখুন), roman_overrides.txt (Banglish), emoji.txt, emoji_keywords.txt, phrases.txt। টেক্সট ফাইলগুলো এডিট করে সহজে বাড়ানো যায়।

## বড় ডিকশনারি
অ্যাপ `assets/words_bn.dict` পড়ে (কম্প্যাক্ট বাইনারি, সাজানো, ফ্রিকোয়েন্সি সহ)। এখন ভেতরে মাত্র ৩০৩টি বীজ-শব্দ আছে (`tools/seed_words.txt`)। নিজের শব্দতালিকা দিয়ে বদলাতে **tools/DICTIONARY.md** দেখুন।

## ফোনেটিক নিয়ম (সংক্ষেপে)
ami→আমি, boi→বই, tOmar→তোমার (বড় O = ো), kkhoma→ক্ষমা, ongko→অঙ্ক, hocche→হচ্ছে, T Th D Dh N→ট ঠ ড ঢ ণ, R Rh→ড় ঢ়, z→য। `o` ব্যঞ্জনের পর কিছু বসায় না (কিন্তু bhalo, koro-র মতো সাধারণ শব্দ ওভাররাইড টেবিলে ঠিক করা আছে)।

## টেস্ট ও CI
`./gradlew test` (বা Studio-তে Run Tests)। GitHub Actions: `.github/workflows/android.yml`।

## রিলিজের আগে
- `targetSdk` Google Play-র বর্তমান শর্ত অনুযায়ী বাড়ান; নিজের `applicationId` ও সাইনিং কী ঠিক করুন।
- PRIVACY.md পূরণ করে হোস্ট করুন, Data Safety ফর্ম দিন।
- শব্দতালিকা/ইমোজি ডেটা ও কোডের লাইসেন্স যাচাই করুন।
- সত্যিকারের ডিভাইসে বিভিন্ন অ্যাপ (WhatsApp, Chrome, Facebook), ল্যান্ডস্কেপ, Android 15 edge-to-edge ও ব্যাটারি-অপ্টিমাইজার (Xiaomi/Oppo) পরীক্ষা করুন।
