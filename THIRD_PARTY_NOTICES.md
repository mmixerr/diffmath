# Компоненты DiffMath

Лицензии сторонних компонентов относятся к соответствующим материалам. Веса, шрифты, скомпилированные библиотеки и фотографии в Git не входят.

- UniMERNet [Small](https://huggingface.co/wanderkid/unimernet_small) и [Tiny](https://huggingface.co/wanderkid/unimernet_tiny), Apache-2.0. [Экспорт ONNX int8 от viveNotes](https://github.com/AquilaIgnis/viveNotes/blob/master/docs/models.md). Веса не меняются. Скрипт преобразует общий ByteLevel-словарь в таблицу байтов с длинами. См. [уведомления и лицензии](app/src/main/assets/licenses).
- [KaTeX 0.16.25](https://github.com/KaTeX/KaTeX), MIT. Из npm-пакета извлекаются скрипт, CSS и WOFF2. display.js и display.css относятся к приложению.
- [ONNX Runtime Android 1.23.2](https://github.com/microsoft/onnxruntime), MIT. См. ORT.txt и ORT-notices.txt в каталоге лицензий.
- [AndroidX ExifInterface 1.3.7](https://developer.android.com/jetpack/androidx/releases/exifinterface), Apache-2.0. [Google ML Kit Text Recognition Latin 16.0.1](https://developers.google.com/ml-kit/terms) поставляется через Maven на условиях Google.
- Для тестов используются [JUnit 4.13.2](https://github.com/junit-team/junit4) под EPL-1.0 и [Robolectric 4.15.1](https://github.com/robolectric/robolectric) под MIT. Версии фиксированы в app/build.gradle.
