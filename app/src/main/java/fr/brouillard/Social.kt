package fr.brouillard

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.widget.EditText
import android.widget.Toast
import java.util.UUID

/** Ce qu'un joueur partage : jamais sa position ni ses rues. */
data class Joueur(val code: String, val pseudo: String, val km: Double, val villes: Int)

/** Le futur serveur devra remplir ce contrat. Appels hors du fil principal. */
interface ServeurJeu {
    fun publier(moi: Joueur)
    fun ajouterAmi(monCode: String, codeAmi: String): Boolean // demande à accepter par l'ami
    fun retirerAmi(monCode: String, codeAmi: String)
    fun amis(monCode: String): List<Joueur> // amis acceptés seulement
}

object PasDeServeur : ServeurJeu {
    override fun publier(moi: Joueur) {}
    override fun ajouterAmi(monCode: String, codeAmi: String) = false
    override fun retirerAmi(monCode: String, codeAmi: String) {}
    override fun amis(monCode: String) = emptyList<Joueur>()
}

object Social {
    /** Passer à true une fois le vrai serveur branché ci-dessous. */
    const val ACTIF = false
    private val serveur: ServeurJeu = PasDeServeur

    private fun moi(c: Context): Joueur {
        val p = c.getSharedPreferences("social", 0)
        val code = p.getString("code", null)
            ?: UUID.randomUUID().toString().take(8).uppercase().also { p.edit().putString("code", it).apply() }
        val villes = c.getSharedPreferences("jeu", 0).getStringSet("faites", emptySet())!!.size
        return Joueur(code, p.getString("pseudo", "Explorateur")!!, Profil.km(c), villes)
    }

    fun show(a: Activity) {
        Thread {
            try {
                val moi = moi(a)
                serveur.publier(moi)
                val classement = (serveur.amis(moi.code) + moi).sortedByDescending { it.km }
                    .joinToString("\n") { "${it.pseudo} : %.1f km, ${it.villes} ville(s)".format(it.km) }
                a.runOnUiThread {
                    val champ = EditText(a).apply { hint = "Code d'un ami" }
                    AlertDialog.Builder(a).setTitle("Amis · mon code : ${moi.code}")
                        .setMessage(classement).setView(champ).setNegativeButton("Fermer", null)
                        .setPositiveButton("Ajouter") { _, _ ->
                            val code = champ.text.toString().trim().uppercase()
                            Thread {
                                val ok = try { serveur.ajouterAmi(moi.code, code) } catch (e: Exception) { false }
                                a.runOnUiThread { Toast.makeText(a, if (ok) "Demande envoyée" else "Impossible d'ajouter", Toast.LENGTH_SHORT).show() }
                            }.start()
                        }.show()
                }
            } catch (e: Exception) {
                a.runOnUiThread { Toast.makeText(a, "Serveur injoignable", Toast.LENGTH_SHORT).show() }
            }
        }.start()
    }
}
