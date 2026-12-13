package com.nailstudio.backend;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** Configura y pone en marcha el backend de NailStudio. */
@SpringBootApplication
public class NailStudioApplication {

	/** Inicia el servidor y carga el contexto de la aplicación. */
	public static void main(String[] args) {
		SpringApplication.run(NailStudioApplication.class, args);
	}

}
