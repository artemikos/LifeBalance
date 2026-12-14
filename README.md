# LIFE BALANCE 1.0

Шаги · Тренировки (GPS + OpenStreetMap) · Экранное время. Kotlin, Compose, Material 3, Hilt, Room (KSP), DataStore, WorkManager, osmdroid.

## Открыть
Android Studio (Ladybug 2024.2+ / новее), JDK 17: File → Open → папка проекта. Gradle Wrapper скачается по `gradle-wrapper.properties` (Gradle 8.9).

## Что проверить при Gradle Sync
1. AGP 8.7.3 + Gradle 8.9 + Kotlin 2.0.21 + KSP 2.0.21-1.0.28: версии KSP и Kotlin должны совпадать по префиксу. Если Studio предложит обновить AGP — можно принять.
2. Плагин `org.jetbrains.kotlin.plugin.compose` (Kotlin 2.x) заменяет `composeOptions`; блока `kotlinCompilerExtensionVersion` быть не должно.
3. KSP-процессоры подключены три: Room, Hilt, `androidx.hilt:hilt-compiler` (нужен для `@HiltWorker`). Если Hilt ругается на WorkManager — проверь, что инициализатор WorkManager убран в манифесте (он убран).
4. `osmdroid-android:6.1.20` берётся с Maven Central, `play-services-location:21.3.0` — с Google Maven.
5. `app/schemas/` создаётся при первой сборке (`exportSchema = true`) — коммить в git.
6. Если версия Compose BOM 2024.12.01 недоступна, возьми ближайшую из `compose-bom` в `libs.versions.toml`.

## Состояние проекта
Пакет `com.lifebalance`:
- `core` — Dates, Fmt, Geo
- `domain` — Models (WorkoutType, RoutePoint, RecordingState…), StepEstimates, RecommendationEngine
- `di` — AppModule (Room, DataStore, Fused, SensorManager, @AppScope)
- `data/db` — Entities, Daos, AppDatabase (v1)
- `data/prefs` — SettingsRepository (тема, цель, профиль)
- `data/steps` — StepRepository (baseline, перезагрузка, смена суток), StepWorker (15 мин)
- `data/usage` — UsageRepository (queryEvents), AppInfoProvider
- `data/workout` — GpsFilter, WorkoutRecorder, TrackingService (FGS location), LocationSource, WorkoutRepository
- `data/DataRepository` — удаление данных, debug-сид
- `ui/theme`, `ui/components`, `ui/map`, `ui/navigation`, `ui/home|activity|screentime|workout|routes|profile|permissions`

## Отличия от ТЗ (и почему)
- `TrackPoint` и `Workout` получили служебные поля: `TrackPoint.id` (PK), `Workout.stepsAtStart` и `Workout.status` (нужны для шагов за тренировку и восстановления записи).
- Маркер позиции — собственный `Overlay`, а не `Marker`: иконка типа остаётся прямо, а указатель направления поворачивается по bearing (у `Marker` вращалась бы вся иконка).
- Уведомления в экранном времени не показываются: без NotificationListener Android не отдаёт их счётчик. Разблокировки — по KEYGUARD_HIDDEN, показываются только если события есть.
- `movingTime` — время активной записи без пауз.
- Восстановление записи после убийства процесса: точки уже в Room; сервис поднимается, когда приложение открыто (Android 12+ не даёт стартовать location-FGS из фона).
- История экранного времени ограничена тем, сколько системе хранит событий (обычно ~7–10 дней): более ранние дни могут быть пустыми.
- Тестовые данные (шаги и маршруты) — только в debug-сборке, кнопка в Профиле.

## Проверка после первого запуска
1. Выдай «Физическая активность» → пройди пару десятков шагов: кольцо на Главной растёт.
2. Маршруты → Начать → тип → выдай геолокацию → «Начать»: на карте появляется маркер, в шторке — уведомление с Пауза/Стоп.
3. Экран → Разрешить доступ → включи Life Balance в системных настройках → вернись: список приложений заполнится.
4. Профиль → тема Светлая/Тёмная: карта переключает фильтр тайлов.
5. Для проверки без прогулки: Профиль → «Заполнить тестовыми данными» (debug).
