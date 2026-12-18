// La introducción: tapa la ventana con un velo oscuro, deja a la vista (con borde rojo) los controles
// del paso y, al lado, la tarjeta de Doll con la explicación, que se escribe de a poco.
// Siguiente: botón, Enter, Espacio, → o clic en cualquier lado. Esc la cierra.
#pragma once

#include <QList>
#include <QPixmap>
#include <QRect>
#include <QString>
#include <QTimer>
#include <QWidget>

#include <functional>
#include <optional>

class QLabel;
class QPushButton;

struct PasoIntro {
    QList<QWidget *> widgets;
    QString texto;
};

class IntroDoll : public QWidget {
    Q_OBJECT
public:
    static constexpr int MARGEN = 6;   // aire alrededor de lo que se ilumina

    IntroDoll(QWidget *ventana, const QList<PasoIntro> &pasos, const QPixmap &avatar, std::function<void()> alTerminar);

    void empezar();
    void ir(int paso);
    void siguiente();
    void terminar();
    // Rectángulo (en la ventana) que se ilumina en este paso, o nada si no hay qué señalar
    std::optional<QRect> zona() const;

    QList<PasoIntro> pasos;
    int paso = -1;
    QWidget *tarjeta = nullptr;
    QLabel *texto = nullptr;

protected:
    bool eventFilter(QObject *objeto, QEvent *evento) override;
    bool event(QEvent *evento) override;
    void paintEvent(QPaintEvent *evento) override;
    void mousePressEvent(QMouseEvent *evento) override;
    void mouseReleaseEvent(QMouseEvent *evento) override;
    void wheelEvent(QWheelEvent *evento) override;
    void keyPressEvent(QKeyEvent *evento) override;

private:
    void escribir();
    void completar();
    void acomodar();

    QWidget *ventana_;
    std::function<void()> alTerminar_;
    QString textoCompleto_;
    int letras_ = 0;
    int anchoTarjeta_ = 0;
    QLabel *avatar_ = nullptr;
    QLabel *etiquetaPaso_ = nullptr;
    QPushButton *botonSaltar_ = nullptr;
    QPushButton *botonAtras_ = nullptr;
    QPushButton *botonSiguiente_ = nullptr;
    QString textoSiguiente_;
    QTimer maquina_;
};
