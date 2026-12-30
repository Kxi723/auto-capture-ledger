# Privacy policy of Kept

Last updated on 30 December 2026

Kept is a personal bookkeeping app for Android. It has no server, no account, no ads and no analytics. The developer never receives your entries or any other data from your phone.

## What stays on your phone

* Your entries, accounts, categories, budgets, IOUs, card pictures and settings are kept in the private storage of the app.
* If you allow notification access, Kept reads notifications only from the apps you choose. A payment it recognises is kept for up to 30 days, and one it does not recognise for up to 7 days. Messages that look like a one time code are not kept.
* If a rule points out the shop, Kept remembers which category you gave it. Only a fingerprint of the name is stored, on this phone, and it is part of no backup.
* The API key for receipts and voice is encrypted by Android and is not part of any backup made by the app.

If backup is turned on in the settings of your phone, Android may include app data in its own backup to your Google Account. Notifications and the API key are left out of it.

## Google Drive

Connecting Google Drive is your choice. Kept then saves backup files to your own Drive, in a folder named Kept.

* The permission is limited to files that Kept made. It cannot see anything else in your Drive.
* A backup holds your entries, accounts, categories and card pictures, and the apps, rules and accounts you chose for automatic payments. It holds no notifications, no API key and not the name you gave for your own transfers.
* Backups go straight from your phone to your Drive and are used only to restore your data. The files are not encrypted by the app, so anyone who can open your Drive can read them.
* The newest 30 daily backups are kept, and older ones are removed.
* Data from Google is never sold, never used for advertising and never shared with anyone.

Kept's use of information received from Google APIs follows the [Google API Services User Data Policy](https://developers.google.com/terms/api-services-user-data-policy), including the Limited Use requirements.

## Receipts and voice

This feature is off until you add your own key for the Gemini API. When you use it, the photo or recording is sent to Google together with the names of your categories. A recording is also sent with the names of your accounts, so that the right one can be chosen. Google handles this under the [Gemini API terms](https://ai.google.dev/gemini-api/terms). On the phone, the photo or recording is deleted after you confirm the entry.

## Other connections

* Exchange rates come from frankfurter.dev. Only the two currency codes are sent.
* Updates come from GitHub. Only the version file and the app itself are downloaded.

As with any connection, these services can see your IP address.

## Deleting your data

* Uninstalling Kept removes everything it stored on your phone.
* Backups in Google Drive stay until you delete the folder named Kept.
* You can take back the Drive permission at any time in the [connections of your Google Account](https://myaccount.google.com/connections).

## Changes and questions

Changes to this policy appear on this page with a new date. For questions, please open an issue in the [project on GitHub](https://github.com/Kxi723/auto-capture-ledger/issues).
