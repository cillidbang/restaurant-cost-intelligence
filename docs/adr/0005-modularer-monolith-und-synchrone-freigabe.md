# Modularer Monolith mit Spring Modulith, Freigabe schreibt Preise synchron

Die Anwendung ist eine Spring-Boot-Anwendung in einem Maven-Modul, geschnitten in die Module `documents`, `suppliers`, `extraction`, `matching`, `checks`, `ingredients`, `prices` und `recipes` (`suppliers` ergänzt mit Ticket #16). Jedes Modul ist ein Top-Level-Paket mit kleiner öffentlicher Schnittstelle, `ApplicationModules.verify()` lässt den Build bei Zugriffen auf fremde Interna oder Zyklen fehlschlagen. `checks` ist eine reine Funktion (Entwurf + Kontext → Prüfbefunde) ohne Datenbank, damit alle Prüfregeln direkt gegen den Testkorpus laufen.

Die Freigabe in `documents` ruft `prices.record(...)` bzw. bei einer Revision `prices.supersede(...)` synchron in derselben Transaktion auf, nicht über ein Modulith-Event: Event-Listener laufen erst nach dem Commit, und ein freigegebener Beleg ohne Preisdatensätze wäre ein inkonsistenter Zustand. Events werden nur dort verwendet, wo Verzögerung unschädlich ist.

Verworfen: mehrere Maven-Module oder Dienste (Mehraufwand ohne Nutzen bei einer lokalen Einzelinstanz) und reine Paketkonventionen ohne Prüfung (zerfallen unbemerkt).
