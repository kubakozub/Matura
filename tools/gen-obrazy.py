#!/usr/bin/env python3
"""Generuje katalog grafik pikselowych dla kodu wspolnego (Android + iOS).

Zrodlo: app/src/androidMain/res/drawable-nodpi/*.png
Wynik:  app/src/commonMain/kotlin/com/matura/app/ui/Px.kt          (Px.coin = Obraz("coin"))
        app/src/androidMain/kotlin/com/matura/app/ui/Px.android.kt (nazwa -> R.drawable.*)

Uruchom po dodaniu lub usunieciu grafiki:  python3 tools/gen-obrazy.py
iOS bierze te same pliki PNG prosto z katalogu drawable-nodpi (iosApp/project.yml).
"""
import os

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SRC = os.path.join(ROOT, 'app/src/androidMain/res/drawable-nodpi')
COMMON = os.path.join(ROOT, 'app/src/commonMain/kotlin/com/matura/app/ui/Px.kt')
ANDROID = os.path.join(ROOT, 'app/src/androidMain/kotlin/com/matura/app/ui/Px.android.kt')

# Ikona launchera jest tylko dla Androida (mipmap-anydpi-v26); kod gry jej nie uzywa.
SKIP = {'ic_launcher_sprite'}

names = sorted(f[:-4] for f in os.listdir(SRC) if f.endswith('.png') and f[:-4] not in SKIP)

common = '''package com.matura.app.ui

// PLIK GENEROWANY przez tools/gen-obrazy.py z app/src/androidMain/res/drawable-nodpi.
// Nie edytuj recznie — po dodaniu grafiki uruchom skrypt ponownie.

/**
 * Grafiki pikselowe gry, dostepne z kodu wspolnego. Nazwy sa nazwami plikow PNG, wiec
 * dawne `R.drawable.coin` to teraz `Px.coin`. Android laduje je dalej z res/drawable-nodpi
 * (bez skalowania), iOS z tego samego katalogu `drawable-nodpi` dolaczonego do paczki — patrz [obraz].
 */
@Suppress("ObjectPropertyName")
object Px {
''' + ''.join(f'    val {n} = Obraz("{n}")\n' for n in names) + '}\n'

android = '''package com.matura.app.ui

import com.matura.app.R

// PLIK GENEROWANY przez tools/gen-obrazy.py. Nie edytuj recznie.
// Bezposrednie odwolania R.drawable.* (a nie getIdentifier) — inaczej R8 z shrinkResources
// uznalby grafiki za nieuzywane i wycial je z paczki.

internal fun androidDrawable(nazwa: String): Int = when (nazwa) {
''' + ''.join(f'    "{n}" -> R.drawable.{n}\n' for n in names) + '''    else -> error("Brak grafiki: $nazwa")
}
'''

for path, text in ((COMMON, common), (ANDROID, android)):
    with open(path, 'w') as fh:
        fh.write(text)
print(f'{len(names)} grafik')
