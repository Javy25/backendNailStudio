CREATE TABLE cliente (
    id BIGINT NOT NULL AUTO_INCREMENT,
    nombre_completo VARCHAR(150) NOT NULL,
    email VARCHAR(254),
    contrasena VARCHAR(100),
    numero VARCHAR(32),
    run VARCHAR(10),
    fecha_nacimiento DATE,
    direccion VARCHAR(255),
    region VARCHAR(100),
    comuna VARCHAR(100),
    rol VARCHAR(20),
    estado VARCHAR(20),
    fecha_creacion DATETIME(6),
    CONSTRAINT uk_cliente_email UNIQUE (email),
    PRIMARY KEY (id)
) ENGINE=InnoDB;

CREATE TABLE nailstudio_categoria (
    id VARCHAR(100) NOT NULL,
    nombre VARCHAR(150) NOT NULL,
    descripcion VARCHAR(600),
    CONSTRAINT uk_nailstudio_categoria_nombre UNIQUE (nombre),
    PRIMARY KEY (id)
) ENGINE=InnoDB;

CREATE TABLE nailstudio_servicio (
    id VARCHAR(100) NOT NULL,
    nombre VARCHAR(150) NOT NULL,
    descripcion VARCHAR(600) NOT NULL,
    descripcion_completa VARCHAR(2000) NOT NULL,
    duracion_minutos INT NOT NULL,
    precio INT NOT NULL,
    imagen VARCHAR(1000) NOT NULL,
    categoria_id VARCHAR(100) NOT NULL,
    estado VARCHAR(30) NOT NULL,
    CONSTRAINT uk_nailstudio_servicio_nombre UNIQUE (nombre),
    PRIMARY KEY (id)
) ENGINE=InnoDB;

CREATE TABLE nailstudio_servicio_caracteristica (
    servicio_id VARCHAR(100) NOT NULL,
    caracteristica VARCHAR(150) NOT NULL,
    CONSTRAINT fk_servicio_caracteristica_servicio
        FOREIGN KEY (servicio_id) REFERENCES nailstudio_servicio (id)
) ENGINE=InnoDB;

CREATE TABLE nailstudio_promocion (
    id VARCHAR(100) NOT NULL,
    nombre VARCHAR(150) NOT NULL,
    descripcion VARCHAR(600) NOT NULL,
    imagen VARCHAR(1000) NOT NULL,
    precio_original INT NOT NULL,
    precio_promocional INT NOT NULL,
    porcentaje_descuento INT NOT NULL,
    fecha_inicio DATE NOT NULL,
    fecha_fin DATE NOT NULL,
    estado VARCHAR(30) NOT NULL,
    PRIMARY KEY (id)
) ENGINE=InnoDB;

CREATE TABLE nailstudio_promocion_descuento (
    promocion_id VARCHAR(100) NOT NULL,
    servicio_id VARCHAR(100) NOT NULL,
    porcentaje_descuento INT NOT NULL,
    CONSTRAINT fk_promocion_descuento_promocion
        FOREIGN KEY (promocion_id) REFERENCES nailstudio_promocion (id)
) ENGINE=InnoDB;

CREATE TABLE nailstudio_reserva (
    id VARCHAR(36) NOT NULL,
    nombre VARCHAR(100) NOT NULL,
    apellido VARCHAR(100) NOT NULL,
    email VARCHAR(150) NOT NULL,
    telefono VARCHAR(40) NOT NULL,
    fecha DATE NOT NULL,
    hora TIME(6) NOT NULL,
    subtotal INT NOT NULL,
    descuento INT NOT NULL,
    total INT NOT NULL,
    estado VARCHAR(50) NOT NULL,
    estado_pago VARCHAR(30) NOT NULL,
    fecha_creacion DATETIME(6) NOT NULL,
    mercado_pago_preference_id VARCHAR(100),
    PRIMARY KEY (id)
) ENGINE=InnoDB;

CREATE TABLE nailstudio_reserva_servicio (
    reserva_id VARCHAR(36) NOT NULL,
    servicio_id VARCHAR(100),
    nombre_servicio VARCHAR(150),
    precio_servicio INT,
    duracion_minutos INT,
    CONSTRAINT fk_reserva_servicio_reserva
        FOREIGN KEY (reserva_id) REFERENCES nailstudio_reserva (id)
) ENGINE=InnoDB;

CREATE TABLE nailstudio_carrito (
    id BIGINT NOT NULL AUTO_INCREMENT,
    cliente_id BIGINT NOT NULL,
    CONSTRAINT uk_nailstudio_carrito_cliente UNIQUE (cliente_id),
    CONSTRAINT fk_nailstudio_carrito_cliente
        FOREIGN KEY (cliente_id) REFERENCES cliente (id),
    PRIMARY KEY (id)
) ENGINE=InnoDB;

CREATE TABLE nailstudio_carrito_servicio (
    carrito_id BIGINT NOT NULL,
    servicio_id VARCHAR(100) NOT NULL,
    CONSTRAINT fk_nailstudio_carrito_servicio_carrito
        FOREIGN KEY (carrito_id) REFERENCES nailstudio_carrito (id)
) ENGINE=InnoDB;

CREATE TABLE password_reset_token (
    id BIGINT NOT NULL AUTO_INCREMENT,
    cliente_id BIGINT NOT NULL,
    token_hash VARCHAR(64) NOT NULL,
    expires_at DATETIME(6) NOT NULL,
    CONSTRAINT uk_password_reset_token_cliente UNIQUE (cliente_id),
    CONSTRAINT uk_password_reset_token_hash UNIQUE (token_hash),
    CONSTRAINT fk_password_reset_token_cliente
        FOREIGN KEY (cliente_id) REFERENCES cliente (id),
    PRIMARY KEY (id)
) ENGINE=InnoDB;

CREATE TABLE mensaje_contacto (
    id BIGINT NOT NULL AUTO_INCREMENT,
    nombre VARCHAR(150) NOT NULL,
    correo VARCHAR(254) NOT NULL,
    telefono VARCHAR(20) NOT NULL,
    asunto VARCHAR(100) NOT NULL,
    mensaje VARCHAR(2000) NOT NULL,
    fecha_creacion DATETIME(6) NOT NULL,
    PRIMARY KEY (id)
) ENGINE=InnoDB;
