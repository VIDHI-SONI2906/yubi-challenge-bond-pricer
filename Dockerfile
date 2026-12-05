# ---- build stage: compiles and runs the full test suite; a failing invariant fails the build
FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
COPY src ./src
COPY tests ./tests
RUN mvn -B -q package

# ---- runtime stage
FROM eclipse-temurin:21.0.5_11-jre
WORKDIR /app
COPY --from=build /app/target/bond-pricer.jar /app/bond-pricer.jar
COPY data ./data
ENTRYPOINT ["java", "-jar", "/app/bond-pricer.jar"]
CMD ["--input", "/app/data/sample_bonds.csv", "--output", "/app/out/results.csv", "--benchmark", "200000"]
