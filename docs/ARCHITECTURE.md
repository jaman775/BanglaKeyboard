# Architecture
Single module: `feature` (UI) -> `domain` (models, interfaces) <- `data` (implementations).
`core` holds shared design and navigation. `di/AppContainer` does manual injection.
Theme is stored in DataStore; language is stored by AppCompat per-app locales.
The `article/{id}` route is declared; argument handling comes with real articles.
