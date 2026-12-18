// Los dos widgets propios que aparecen «promovidos» en interfaz/ventana.ui.
#pragma once

#include <QAudioFormat>
#include <QList>
#include <QSlider>
#include <QTimer>
#include <QWidget>

#include <array>

class QAudioBuffer;

// Barra de progreso: un clic salta a ese punto (no de a pasos) y se puede arrastrar.
class BarraTiempo : public QSlider {
    Q_OBJECT
public:
    explicit BarraTiempo(QWidget *padre = nullptr);

protected:
    void mousePressEvent(QMouseEvent *evento) override;
};

// Barras rojas con el espectro del audio que está sonando: un filtro de Goertzel por banda sobre
// los últimos 512 valores, unas 30 veces por segundo.
class Visualizador : public QWidget {
    Q_OBJECT
public:
    static constexpr int BANDAS = 20;
    static constexpr int MUESTRAS = 512;
    static constexpr int FRECUENCIA = 22050;

    explicit Visualizador(QWidget *padre = nullptr);
    static QAudioFormat formato();

    void recibir(const QAudioBuffer &buffer);
    void ponerActivo(bool activo) { activo_ = activo; }
    QList<double> niveles() const;

protected:
    void paintEvent(QPaintEvent *evento) override;

private:
    void tic();
    std::array<double, BANDAS> analizar() const;

    std::array<qint16, MUESTRAS> muestras_{};
    std::array<double, MUESTRAS> ventana_{};
    std::array<double, BANDAS> coeficientes_{};
    double referencia_ = 1;
    std::array<double, BANDAS> niveles_{};
    std::array<double, BANDAS> picos_{};
    std::array<double, BANDAS> objetivo_{};
    bool activo_ = false;
    bool datosNuevos_ = false;
    QTimer reloj_;
};
