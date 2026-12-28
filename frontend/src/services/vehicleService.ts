import axios, { AxiosError } from "axios";
import { apiClient } from "./apiClient";
import type { Vehicle } from "../types";

/** Error body returned by the API (RFC 7807 problem detail). */
interface ApiProblem {
  title?: string;
  detail?: string;
  errors?: Record<string, string>;
}

const toError = (error: unknown, fallback: string): Error => {
  if (axios.isAxiosError(error)) {
    const problem = (error as AxiosError<ApiProblem>).response?.data;
    if (problem?.errors) {
      const fields = Object.entries(problem.errors)
        .map(([field, message]) => `${field} ${message}`)
        .join(", ");
      return new Error(`${problem.detail ?? fallback}: ${fields}`);
    }
    if (problem?.detail) {
      return new Error(problem.detail);
    }
  }
  return new Error(fallback);
};

export const getAllVehicles = async (): Promise<Vehicle[]> => {
  const response = await apiClient.get<Vehicle[]>("/vehicles");
  return response.data;
};

export const getVehicleById = async (
  vehicleId: string
): Promise<Vehicle | undefined> => {
  try {
    const response = await apiClient.get<Vehicle>(`/vehicles/${vehicleId}`);
    return response.data;
  } catch (error) {
    if (axios.isAxiosError(error) && error.response?.status === 404) {
      return undefined;
    }
    throw toError(error, "Failed to load vehicle. Please try again.");
  }
};

export const createVehicle = async (vehicleData: Vehicle): Promise<Vehicle> => {
  try {
    const response = await apiClient.post<Vehicle>("/vehicles", vehicleData);
    return response.data;
  } catch (error) {
    throw toError(error, "Failed to create vehicle. Please try again.");
  }
};

/** Not available yet: the update endpoint arrives in Phase 2. */
export const updateVehicle = async (
  vehicleId: string,
  vehicleData: Partial<Vehicle>
): Promise<Vehicle> => {
  try {
    const response = await apiClient.put<Vehicle>(
      `/vehicles/${vehicleId}`,
      vehicleData
    );
    return response.data;
  } catch (error) {
    if (axios.isAxiosError(error) && error.response?.status === 404) {
      throw new Error("Vehicle not found");
    }
    throw toError(error, "Failed to update vehicle. Please try again.");
  }
};
