// Colores de la estética Doll / Murder Drones (los mismos que en Android).
#pragma once

#include <QString>

namespace colores {
inline const QString NEGRO = QStringLiteral("#0a0a0a");        // negro profundo
inline const QString ROJO = QStringLiteral("#ff0033");         // rojo holográfico / ojos de Doll
inline const QString ROJO_OSCURO = QStringLiteral("#330008");  // fondo del visor
inline const QString TEXTO = QStringLiteral("#e0e0e0");        // blanco grisáceo
// Opacidad con la que se dibuja la imagen de fondo
constexpr double ALFA_FONDO = 0.22;
}  // namespace colores
