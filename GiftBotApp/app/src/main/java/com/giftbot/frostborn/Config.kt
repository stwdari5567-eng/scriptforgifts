package com.giftbot.frostborn

/** Все настройки в одном месте. Значения из исходного скрипта (экран 2412x1080, ландшафт). */
object Config {
    const val DS = 0.5                         // экран обрабатывается в половинном разрешении (быстрее)

    // Джойстик и персонаж (доли экрана)
    const val JOY_X = 0.146
    const val JOY_Y = 0.702
    const val JOY_RADIUS = 0.04
    const val CHAR_X = 0.49
    const val CHAR_Y = 0.43

    // Скорость: база 30, бонусы складываются
    const val BASE_SPEED = 30.0
    const val BOOTS_BONUS = 0.35               // 0 если без ботинок
    const val MOUNT_BONUS = 0.40               // 0 пешком, 0.40 медленная лошадь ... 0.60 быстрая
    const val SPEED_K = 0.010                  // если проскакивает/не доходит - подбери
    val MOVE_SPEED = BASE_SPEED * (1 + BOOTS_BONUS + MOUNT_BONUS) * SPEED_K   // px/мс

    const val INTERACT_DIST = 0.05
    const val SEARCH_FRAC = 0.50
    const val BUTTON_THR = 0.78
    const val ITEM_THR = 0.70
    const val INV_THR = 0.72
    const val USE_THR = 0.72
    const val QUICK_THR = 0.66

    const val IDLE_TIMEOUT_MS = 7000L
    const val CHECK_PERIOD_MS = 3000L
    const val IDLE_PLACE_MS = 60000L           // через сколько ставить свой мешок

    const val INV_X = 0.703                    // запасной тап по кнопке инвентаря
    const val INV_Y = 0.898

    val SCALES_UI = doubleArrayOf(0.9, 1.0, 1.1)
    val SCALES_ITEM = doubleArrayOf(0.7, 0.85, 1.0, 1.15, 1.3, 1.5, 1.8)
}
