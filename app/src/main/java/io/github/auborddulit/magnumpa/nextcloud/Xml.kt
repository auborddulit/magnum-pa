package io.github.auborddulit.magnumpa.nextcloud

import java.io.IOException
import java.io.StringReader
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserException
import org.xmlpull.v1.XmlPullParserFactory

internal const val DAV = "DAV:"
internal const val CALDAV = "urn:ietf:params:xml:ns:caldav"
internal const val CALENDARSERVER = "http://calendarserver.org/ns/"

/** Un élément d'une réponse XML du serveur, avec son espace de noms. */
internal class Noeud(val espace: String, val nom: String, val attributs: Map<String, String>) {
    val enfants = mutableListOf<Noeud>()
    var texte = ""

    fun enfants(espace: String, nom: String): List<Noeud> = enfants.filter { it.espace == espace && it.nom == nom }
    fun enfant(espace: String, nom: String): Noeud? = enfants.firstOrNull { it.espace == espace && it.nom == nom }
}

/** Lit une réponse XML. Null si elle est abîmée ou incomplète. Aucune entité externe n'est suivie. */
internal fun lireXml(texte: String): Noeud? = try {
    val lecteur = XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }.newPullParser()
    lecteur.setInput(StringReader(texte))
    val pile = ArrayDeque<Noeud>()
    var racine: Noeud? = null
    var evenement = lecteur.eventType
    while (evenement != XmlPullParser.END_DOCUMENT) {
        when (evenement) {
            XmlPullParser.START_TAG -> {
                val attributs = (0 until lecteur.attributeCount).associate { lecteur.getAttributeName(it) to lecteur.getAttributeValue(it) }
                val noeud = Noeud(lecteur.namespace.orEmpty(), lecteur.name, attributs)
                pile.lastOrNull()?.enfants?.add(noeud)
                if (racine == null) racine = noeud
                pile.addLast(noeud)
            }
            XmlPullParser.TEXT -> pile.lastOrNull()?.let { it.texte += lecteur.text.orEmpty() }
            XmlPullParser.END_TAG -> pile.removeLastOrNull()
        }
        evenement = lecteur.next()
    }
    // Une réponse coupée en route n'est pas lue à moitié : il manquerait des tâches sans que rien le dise.
    racine.takeIf { pile.isEmpty() }
} catch (_: XmlPullParserException) {
    null
} catch (_: IOException) {
    null
}
