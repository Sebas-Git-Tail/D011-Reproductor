// Etiquetas y carátula de un archivo de audio, con TagLib (mp3, flac, ogg, opus, wav, m4a, aac, wma).
#pragma once

#include <QByteArray>
#include <QString>

struct Etiquetas {
    QString titulo;
    QString artista;
    QString album;
    int pista = 0;          // disco*1000 + pista (0 = sin número)
    qint64 duracion = 0;    // ms
};

Etiquetas leerEtiquetas(const QString &ruta);
// Los bytes de la carátula incrustada (la tapa, si hay varias imágenes), o vacío
QByteArray leerPortada(const QString &ruta);
