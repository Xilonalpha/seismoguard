#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
p=app/src/main/java/com/seismoguard/app
out=$(mktemp -d); trap 'rm -rf "$out"' EXIT
kotlinc "$p/ClockAnchor.kt" "$p/ArrivalLocator.kt" "$p/LocationUncertainty.kt" "$p/FdsnText.kt" "$p/Correlation.kt" "$p/EarthquakeEvent.kt" "$p/StationTiming.kt" "$p/StationExchange.kt" "$p/ResearchImport.kt" "$p/LiveCatalogPolicy.kt" "$p/SignedStationBatch.kt" "$p/StationWire.kt" "$p/StationExport.kt" "$p/LanTransport.kt" "$p/DeliveryRetry.kt" "$p/OutboxPolicy.kt" "$p/DynamicDestination.kt" "$p/StationGrouping.kt" "$p/Waveform.kt" "$p/OnsetRefinement.kt" "$p/PhaseNetInput.kt" "$p/GeographicMotion.kt" "$p/SensorContext.kt" "$p/OrientationHistory.kt" "$p/LinearMotion.kt" "$p/NeuralWindow.kt" "$p/ModelTransfer.kt" "$p/CollectiveAnalysis.kt" "$p/MotionDiagnostics.kt" "$p/SixFaceCalibration.kt" "$p/CalibrationProfile.kt" "$p/VibrationFeatures.kt" "$p/TrainingRecord.kt" "$p/RecordingCatalogEvidence.kt" validation/Check.kt -include-runtime -d "$out/check.jar"
java -jar "$out/check.jar"
