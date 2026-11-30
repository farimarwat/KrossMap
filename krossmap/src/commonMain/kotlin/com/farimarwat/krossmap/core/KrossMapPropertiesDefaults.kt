package com.farimarwat.krossmap.core

/**
 * Provides default values for [KrossMapProperties].
 */
public object KrossMapPropertiesDefaults {

    /**
     * Returns the default [KrossMapProperties]: every control and gesture enabled,
     * traffic off (it costs data and battery, so it is opt-in).
     */
    public fun defaults(): KrossMapProperties = KrossMapProperties()
}
