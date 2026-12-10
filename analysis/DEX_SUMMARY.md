# DEX structure summary

- DEX format: `dex\n038\0`
- DEX file: `classes.dex`
- String identifiers: 12,324
- Type identifiers: 3,949
- Method identifiers: 17,002
- Class definitions: 3,108
- App namespace descriptors retained: 3 (`MilaApplication`, `BrowserActivity`, `MilaAutofillService`)
- Non-app namespace classes: 3,105
- Obfuscation: very high; BrowserActivity's superclass and most methods are obfuscated, reducing direct source recoverability.

## Retained app class surface

- `com.milagro.browser.MilaApplication` extends `android.app.Application`; methods `<init>`, `onCreate`.
- `com.milagro.browser.browser.BrowserActivity` is the launcher/browser Activity. Most method names are short/obfuscated; `onActivityResult` remains visible.
- `com.milagro.browser.browser.MilaAutofillService` extends `android.service.autofill.AutofillService`; retains `onFillRequest` and `onSaveRequest`.

## Observable feature and data-model clues in DEX strings

- Profile model and owner/active profile identifiers.
- Tabs and profile-scoped tab positions.
- SQLite tables/indexes for tabs, bookmarks, credentials, addresses, downloads and site permissions.
- Autofill/password storage strings.
- Compose UI, Material 3 and AndroidX WebKit support-library references.
- Web SQL usage limitation messaging is embedded in the app.

## Reverse-engineering implications

R8/ProGuard has removed or renamed most app classes. Rebuild must derive class/module boundaries from call graphs, Compose metadata/debug names and string/resource references. Avoid inventing an original source layout from only the three retained package names.
