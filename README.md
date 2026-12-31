# زاد المسلم

تطبيق أندرويد: مواقيت الصلاة والأذان، المصحف (حفص وقالون) داخل التطبيق، القبلة، الأذكار والمساجد.

## البناء

كل دفعة على `main` تبني التطبيق في GitHub Actions (تبويب Actions، ثم آخر تشغيل، ثم Artifacts):

- `zad-almuslim-release`: ملف APK وملف AAB للنسخة النهائية.
- `zad-almuslim-debug`: ملف APK للتجربة، يتثبت على أي تليفون.

باش تكون النسخة النهائية موقّعة بمفتاح التطبيق، زيد في Settings ← Secrets and variables ← Actions هذي الأسرار:

| الاسم | القيمة |
|---|---|
| `KEYSTORE_BASE64` | ملف `zad-release.jks` محوّل لـ base64 |
| `STORE_PASSWORD` | كلمة سر الملف |
| `KEY_ALIAS` | اسم المفتاح |
| `KEY_PASSWORD` | كلمة سر المفتاح |

المفتاح وكلمات السر ما يتحطوش في الكود أبدًا.

على كمبيوتر: `./gradlew assembleRelease` (يحتاج JDK 21 و Android SDK).
