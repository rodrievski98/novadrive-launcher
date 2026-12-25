package com.novadrive.launcher.data

import java.util.Calendar

/** Frase del día: cambia cada día, en orden. */
object Quotes {
    private val list = listOf(
        "Caminante, no hay camino, se hace camino al andar." to "Antonio Machado",
        "El respeto al derecho ajeno es la paz." to "Benito Juárez",
        "El que lee mucho y anda mucho, ve mucho y sabe mucho." to "Miguel de Cervantes",
        "Un viaje de mil millas comienza con un solo paso." to "Lao Tse",
        "Lo esencial es invisible a los ojos." to "Antoine de Saint-Exupéry",
        "Siempre parece imposible hasta que se hace." to "Nelson Mandela",
        "Quien tiene un porqué para vivir puede soportar casi cualquier cómo." to "Friedrich Nietzsche",
        "Hoy es siempre todavía." to "Antonio Machado",
        "La única manera de hacer un gran trabajo es amar lo que haces." to "Steve Jobs",
        "El éxito es la suma de pequeños esfuerzos repetidos día tras día." to "Robert Collier",
        "No cuentes los días, haz que los días cuenten." to "Muhammad Ali",
        "La felicidad no es algo hecho. Proviene de tus propias acciones." to "Dalái Lama",
        "Mientras respiro, espero." to "Cicerón",
        "El mundo es un libro, y quienes no viajan leen solo una página." to "San Agustín",
        "Conócete a ti mismo." to "Templo de Apolo en Delfos",
        "Solo sé que no sé nada." to "Sócrates",
        "Pienso, luego existo." to "René Descartes",
        "La imaginación es más importante que el conocimiento." to "Albert Einstein",
        "Caer está permitido; levantarse es obligatorio." to "Proverbio ruso",
        "Ningún mar en calma hizo experto a un marinero." to "Proverbio inglés",
        "Al que madruga, Dios lo ayuda." to "Refrán popular",
        "La paciencia es amarga, pero su fruto es dulce." to "Jean-Jacques Rousseau",
        "Tu tiempo es limitado; no lo desperdicies viviendo la vida de otro." to "Steve Jobs",
        "Despacio que tengo prisa." to "Refrán popular",
    )

    fun today(): Pair<String, String> {
        val day = Calendar.getInstance().get(Calendar.DAY_OF_YEAR)
        return list[day % list.size]
    }
}
