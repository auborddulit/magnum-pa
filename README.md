# Magnum P.A.

Une app Android qui sert d'assistant administratif : elle part d'une liste de tâches Nextcloud, retrouve les mails et les devis qui s'y rapportent et prépare des propositions de réponse, **sans service Google et sans jamais rien envoyer ni supprimer**.

*Il mène l'enquête sur ta paperasse.*

**En préparation : rien à installer pour l'instant.** Le cahier des charges est dans [`CLAUDE.md`](CLAUDE.md), l'avancement dans [`SUIVI.md`](SUIVI.md), les écrans dans [`maquettes/`](maquettes).

## Ce qu'elle fera

- Lire une liste de tâches dédiée dans Nextcloud Tâches.
- Retrouver dans la boîte mail les échanges liés à chaque tâche, d'après les contacts, noms de domaine et mots-clés que tu y rattaches.
- Lire les devis en PDF : pièces jointes, fichiers importés ou partagés depuis une app de scan.
- Chercher sur le Web, à ta demande, des contacts professionnels pour un projet.
- Proposer un point d'avancement, des brouillons de mail et des questions. Les brouillons arrivent dans le dossier Brouillons de la boîte : tu relis et tu envoies toi-même.

## Vie privée

L'app se connectera au Nextcloud et à la boîte mail que tu règles, et, seulement avec ta clé et ton accord, à l'API Claude (Anthropic). Pour chaque tâche reliée, le titre, la note, le texte des mails liés et les PDF rattachés lui seront envoyés. Pour une recherche sur le Web, seuls ta demande, le titre de la tâche et ses mots-clés partent. **Ces données sortent du téléphone.**

## Licence

GPL-3.0 ou ultérieure. Le dessin de `branding/arcticons/` est sous licence [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/deed.fr), comme les icônes Arcticons. Le look vient du [kit graphisme](https://github.com/auborddulit/kit-graphisme-app) (MIT, police Outfit sous SIL Open Font License).

Application personnelle et non officielle, sans lien avec la série télévisée dont le nom s'amuse.

---

## English

An Android app that works as an administrative assistant: it starts from a Nextcloud task list, finds the related emails and quotes, and drafts replies, with no Google services, and without ever sending or deleting anything.

*On the case of your paperwork.*

Work in progress: nothing to install yet. License: GPL-3.0 or later.
