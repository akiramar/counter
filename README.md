# Counter+

A [tally counter](https://en.wikipedia.org/wiki/Tally_counter) for Android that also remembers when you counted. Every record is stored with its date and time, so you can see the total or only this year, this month or today, compare years, and correct or delete single records.

**[Download the latest version](https://github.com/akiramar/counter/releases/latest)** (APK, Android 7.0 or newer)

<img src="metadata/en-US/images/phoneScreenshots/1.png" width="130" alt="A counter with a daily goal" />&nbsp;<img src="metadata/en-US/images/phoneScreenshots/2.png" width="130" alt="All counters of a group on one screen" />&nbsp;<img src="metadata/en-US/images/phoneScreenshots/3.png" width="130" alt="The overview with yearly totals" />&nbsp;<img src="metadata/en-US/images/phoneScreenshots/4.png" width="130" alt="The calendar of a counter" />&nbsp;<img src="metadata/en-US/images/phoneScreenshots/5.png" width="130" alt="A chart by month" />&nbsp;<img src="metadata/en-US/images/phoneScreenshots/6.png" width="130" alt="The dark theme" />

* Add any amount, now or at a past date and time, with a note if you like
* All counters of a group on one screen, each with its own step
* A goal per day, month, year or in total, with its progress
* A color for each counter, also in groups, charts and on the widget
* Counters and groups in your own order
* Yearly totals and monthly averages, for single counters and for groups
* Charts by hour, day, month or year
* A calendar for counters and groups, with the total of every day, and how many days in a row you counted or reached your daily goal
* Records in a table, summed by day, month or year
* Export to and import from CSV, backup of everything to one file, by hand or automatically
* Home screen widget
* No ads, no tracking, no internet access

## About this fork

Counter+ is a modified version of [gentlecat/counter](https://github.com/gentlecat/counter) by Roman Tsukanov and is developed separately. It has its own application ID, so it installs next to the original. Please report problems with Counter+ [here](https://github.com/akiramar/counter/issues), not to the original project.

Added to the original:

* The date and time of every record, with amounts, notes, and records that can be edited or deleted
* Totals for this year, this month and today
* The overview with yearly totals, monthly averages, charts and calendars
* Groups that add counters up, subtract or weigh them, or show their ratio
* Goals, steps, colors, and a whole group on one screen
* Your own order of counters and groups
* Backup and restore of everything in one file, by hand or automatically

The code is available under the [Apache License 2.0](LICENSE.txt), like the original.

## Building

```
./gradlew assembleRelease
```

JDK 17 or newer and the Android SDK are needed. Without a `release.properties` file the APK is left unsigned.

## Credits

Huge thanks to all [contributors](https://github.com/gentlecat/counter/contributors)
and [translators](https://crowdin.net/project/simple-counter) of the original app.

* Application icon made by @armand-leguillou, recolored for Counter+
* Sounds from [adobeflash.com](https://www.adobeflash.com/download/sounds/clicks/)
