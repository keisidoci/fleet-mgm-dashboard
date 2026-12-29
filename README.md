# Fleet Management Dashboard

Web application for managing automotive fleets, including vehicles, drivers, maintenance schedules, and assignments. Built with React and TypeScript on the frontend and Java 21 / Spring Boot with DynamoDB on the backend, targeting AWS (see [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)).

## 📋 Table of Contents

- [Project Overview](#project-overview)
- [Setup Instructions](#setup-instructions)
- [Project Structure](#project-structure)
- [Architecture & Design Decisions](#architecture--design-decisions)
- [Features Implemented](#features-implemented)
- [Known Limitations](#known-limitations)
- [Future Improvements](#future-improvements)
- [Technologies Used](#technologies-used)

---

## 🎯 Project Overview

### Brief Description

The Fleet Management Dashboard is a centralized system designed for automotive companies to manage large fleets of vehicles, track driver assignments, monitor maintenance schedules, and generate reports. The application provides role-based access control, ensuring that users only see and interact with data appropriate for their role.

### Key Features Implemented

- **Authentication & Role-Based Access Control (RBAC)**: Three user roles (Admin, Fleet Manager, Driver) with different permission levels
- **Vehicle Management**:Create and Read operations for vehicles.
- **Dashboard**: Real-time metrics, charts and graphs for fleet analytics
- **Backend API Integration**: Spring Boot REST API backed by DynamoDB (vehicles today, the rest in progress)
- **Responsive Design**: Mobile-friendly interface using Tailwind CSS

---

## 🚀 Setup Instructions

### Prerequisites

- JDK 21 (e.g. Eclipse Temurin)
- Node.js 20+ and npm
- A Docker-compatible engine (Rancher Desktop with the dockerd engine, Docker Desktop or Colima)
- Git

Gradle is not required: the repository ships the Gradle wrapper (`gradlew` / `gradlew.bat`).

### Running the Application

1. **Start DynamoDB Local** (from the repository root)

   ```bash
   docker compose up -d
   ```

   DynamoDB Local listens on `http://localhost:8000`; a table browser runs on `http://localhost:8001`.
   Data is in memory and resets when the container restarts.

2. **Start the backend** (new terminal, repository root)

   ```bash
   ./gradlew :backend:bootRun
   ```

   On Windows use `gradlew.bat :backend:bootRun`. The API runs on `http://localhost:8080/api/v1`.
   On first start it creates the `fleet` table and seeds 300 vehicles, 7 drivers, assignments, maintenance and fuel records.

3. **Start the frontend** (new terminal)

   ```bash
   cd frontend
   npm install
   npm run dev
   ```

   The frontend runs on `http://localhost:5173` and proxies `/api` to the backend.

4. **Access the Application**
   - Open your browser and navigate to `http://localhost:5173`
   - Use the following demo credentials:
     - **Admin**: `admin` / `admin123`
     - **Fleet Manager**: `manager` / `manager123`
     - **Driver**: `driver` / `driver123`

### Running the tests

```bash
./gradlew build
```

Backend integration tests start DynamoDB Local in a container (Testcontainers), so the container engine must be running.

### Deploying to AWS

Infrastructure is AWS CDK in Java (`infra/`); see [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) §7–8.
Normally a push to `main` deploys everything. To deploy from a laptop (AWS CLI profile `fleet`, signed in with `aws sso login --profile fleet`):

```bash
npx aws-cdk@2.1152.0 diff --profile fleet
npx aws-cdk@2.1152.0 deploy --all --profile fleet
```

The CDK app builds the backend jar and the frontend itself; the container engine must be running for the image build.
The app URL is the `AppUrl` output of `Fleet-Web`. `cdk destroy --all --profile fleet` removes everything.

---

## 📁 Project Structure

```
fleet-mgm-dashboard/
├── backend/                # Spring Boot API (Java 21, Gradle)
│   ├── src/main/java/com/fleet/
│   │   ├── common/         # DynamoDB setup, error handling, validation
│   │   ├── vehicle/        # Vehicle API (controller, service, repository)
│   │   ├── driver/ assignment/ maintenance/ fuel/   # Table items (APIs in Phase 2)
│   │   └── seed/           # Loads the demo fleet into an empty table
│   ├── src/main/resources/seed/   # Demo data (JSON)
│   └── build.gradle.kts
│
├── docs/ARCHITECTURE.md    # Target AWS architecture and delivery phases
├── docker-compose.yml      # DynamoDB Local for development
├── settings.gradle.kts     # Gradle build (backend now; lambdas and infra later)
│
├── frontend/                # React application
│   ├── src/
│   │   ├── app/            # Redux store configuration
│   │   │   ├── slices/     # Redux slices (auth)
│   │   │   └── store.ts
│   │   ├── components/     # Reusable components
│   │   │   ├── PermissionGuard.tsx
│   │   │   ├── ProtectedRoute.tsx
│   │   │   └── StatusBadge.tsx
│   │   ├── features/       # Feature-based modules
│   │   │   ├── auth/       # Authentication
│   │   │   ├── dashboard/  # Dashboard page
│   │   │   ├── vehicles/   # Vehicle management
│   │   │   ├── drivers/    # Driver management (placeholder)
│   │   │   ├── maintenance/# Maintenance management (placeholder)
│   │   │   └── admin/      # Admin panel (placeholder)
│   │   ├── hooks/          # Custom React hooks
│   │   ├── layouts/        # Layout components
│   │   ├── routes/         # Route configuration
│   │   ├── services/       # API services and mock data
│   │   ├── types/          # TypeScript types
│   │   └── utils/          # Utility functions
│   ├── package.json
│   └── vite.config.ts
│
└── README.md
```

### Why This Structure?

- **Feature-Based Organization**: Each major feature (vehicles, drivers, maintenance) has its own folder, making it easy to locate and maintain related code
- **Separation of Concerns**: Clear separation between UI components, business logic (services), and state management
- **Scalability**: The structure supports easy addition of new features without cluttering existing code
- **Type Safety**: Centralized type definitions ensure consistency across the application
- **Backend/Frontend Separation**: Independent deployment and scaling capabilities

---

## 🏗️ Architecture & Design Decisions

### State Management Approach

**Redux Toolkit** was chosen for state management because:

- **Centralized State**: Authentication state is shared across multiple components
- **DevTools**: Excellent debugging capabilities with Redux DevTools
- **Predictable Updates**: Clear data flow makes the application easier to reason about
- **Async Actions**: Built-in support for async operations with `createAsyncThunk`

**Current State Structure:**

```typescript
{
  auth: {
    user: StoredUser | null,
    isAuthenticated: boolean,
    isLoading: boolean
  }
}
```

### Why These Patterns?

1. **Lazy Loading Routes**: All feature components are lazy-loaded to improve initial page load time
2. **Permission-Based Rendering**: `PermissionGuard` component conditionally renders UI elements based on user permissions
3. **Service Layer Pattern**: API calls are abstracted into service functions, making it easy to switch between mock data and real APIs
4. **Custom Hooks**: `usePermissions` and `useUser` hooks provide clean access to authentication state

### Trade-offs Considered

1. **DynamoDB single-table design**

   - **Chosen**: one table with overloaded keys and two GSIs (see docs/ARCHITECTURE.md §3)
   - **Trade-off**: queries must be planned up front; in return invariants such as unique VINs are enforced by DynamoDB transactions

2. **Migration in phases**
   - **Chosen**: vehicles are served by the Spring Boot API; drivers, maintenance, fuel and assignments still use frontend mock data until Phase 2
   - **Trade-off**: for now some screens read the API and others read mock data

### Libraries Added and Why

- **AG Grid React**: Enterprise-grade data grid with built-in sorting, filtering, and pagination
- **Recharts**: Lightweight charting library for data visualization
- **React Icons**: Comprehensive icon library for consistent UI
- **Axios**: HTTP client with interceptors for error handling and request/response transformation
- **Tailwind CSS**: Utility-first CSS framework for rapid UI development

---

## ✅ Features Implemented

### Authentication & RBAC

- ✅ Mock login system with 3 user roles
- ✅ Redux state management for authentication
- ✅ Route protection based on roles
- ✅ Permission-based UI components
- ✅ Session persistence using localStorage
- ✅ Logout functionality
- ✅ Unauthorized access handling

### Vehicle Management

#### Vehicle List Page

- ✅ AG Grid data table with 300+ vehicles
- ✅ All required columns (ID, Make, Model, Year, VIN, Status, Mileage, Last Service, Assigned Driver)
- ✅ Sorting on all columns
- ✅ Filtering (text, number, date filters)
- ✅ Pagination (default 50 rows per page)
- ✅ Row selection (single and multiple)
- ✅ Custom status badges (color-coded)
- ✅ Click to navigate to detail page
- ✅ Loading, error, and empty states
- ✅ Search functionality
- ✅ Role-based filtering (drivers see only their vehicles)

#### Vehicle Detail Page

- ✅ Basic Information Card (all specs)
- ✅ Status indicator with badge
- ✅ Edit button with permission check
- ✅ Maintenance History with timeline view
- ✅ Filter by service type and date range
- ✅ Fuel & Mileage Analytics
- ✅ Assignment History
- ✅ 404 handling for vehicle not found
- ✅ Empty states for no maintenance/assignments

#### Add New Vehicle Form

- ✅ All required fields with validation
- ✅ All optional fields
- ✅ Real-time validation with error messages
- ✅ VIN validation (17 alphanumeric characters)
- ✅ Year validation (1990-current year)
- ✅ Mileage validation (positive number)
- ✅ Duplicate VIN check (backend)
- ✅ Disabled submit until valid
- ✅ Success/error messages
- ✅ Confirm dialog before leaving with unsaved changes
- ✅ Cancel button returns to previous page
- ⚠️ Edit vehicle form has no backend API implemented

#### Vehicle Dashboard

- ✅ Summary Cards (Total, Active, In Maintenance, Retired, Service Due Soon)
- ✅ Quick Stats (Total Fleet Mileage, Average Vehicle Age, Monthly Maintenance Cost)
- ✅ Recent Activity (Last 5 vehicles, Recent maintenance, Recent assignments)
- ✅ Responsive grid layout
- ✅ Clickable cards navigate to detail pages
- ✅ Role-based views (drivers see filtered data)

### Backend Integration (Partial)

- ✅ Spring Boot 4 (Java 21) REST API on DynamoDB
- ✅ GET `/api/v1/vehicles` - list vehicles
- ✅ GET `/api/v1/vehicles/{id}` - one vehicle (404 problem response if missing)
- ✅ POST `/api/v1/vehicles` - create vehicle with validation; duplicate VIN → 409 (enforced by a DynamoDB transaction)
- ✅ RFC 7807 error responses with per-field validation messages
- ✅ Health endpoint (`/actuator/health`)
- ✅ Integration tests against DynamoDB Local (Testcontainers)
- ⚠️ Drivers, assignments, maintenance and fuel endpoints come in Phase 2

### Technical Implementation

- ✅ Redux Toolkit with slices
- ✅ Lazy loading for routes
- ✅ Component memoization (useMemo, useCallback)
- ✅ Error handling (API errors, form validation, empty states)
- ✅ Loading states (spinners, skeletons)
- ✅ Responsive design with Tailwind CSS
- ✅ TypeScript throughout

---

## ⚠️ Known Limitations

### Incomplete Features

1. **Driver Management**

   - ❌ Driver list page not implemented (placeholder only)
   - ❌ Driver detail page not implemented
   - ❌ Vehicle assignment interface not implemented
   - ❌ Driver search and filtering not implemented

2. **Maintenance Management**

   - Maintenance log implemented only on vehicle details page, with filtering option.
   - ⚠️ Standalone maintenance management page not implemented (placeholder only)
   - ❌ Maintenance schedule view not implemented (placeholder only)
   - ❌ Create maintenance record form not implemented

3. **Reports & Analytics**
   - ❌ Utilization report not implemented
   - ❌ Cost analysis report not implemented
   - ❌ Fleet composition breakdown not implemented

### Known Issues

1. **Local data**

   - DynamoDB Local runs in memory: data resets when the container restarts (the backend re-seeds it)

2. **Backend API Limitations**

   - Vehicles support list, get and create only
   - No PUT (update) or DELETE endpoints yet

3. **Mock Data Dependencies**
   - Maintenance records use mock data (not from API)
   - Driver data uses mock data
   - Assignment history uses mock data
   - Fuel records use mock data

---

## 🔮 Future Improvements

1. **Backend API Expansion**

   - Add PUT endpoint for updating vehicles
   - Add DELETE endpoint for removing vehicles
   - Implement maintenance record endpoints
   - Implement driver management endpoints

2. **AWS deployment**

   - CDK (Java) stacks, GitHub Actions deploys, Lambdas — see docs/ARCHITECTURE.md

3. **Driver Management**

   - Complete driver list page with AG Grid
   - Implement driver detail page
   - Build vehicle assignment interface
   - Add driver search and filtering

4. **Maintenance Management**

   - Implement maintenance schedule calendar view
   - Create maintenance log with filtering
   - Build create/edit maintenance record form
   - Add maintenance reminders and notifications

5. **Reports & Analytics**

   - Dedicated reports section with multiple report types
   - Utilization report (vehicle usage statistics)
   - Cost analysis report (maintenance costs breakdown)
   - Fleet composition analysis
   - Export reports to PDF/Excel

6. **Performance Optimizations**
   - Implement React Query for better caching
   - Add service worker for offline support

7. **User Experience**
   - Add toast notifications for success/error messages
   - Implement optimistic UI updates
   - Add keyboard shortcuts
   - Improve mobile responsiveness
   - Add dark mode support

8. **Testing**
   - Unit tests for utility functions
   - Integration tests for API endpoints
   - Component tests with React Testing Library
   - E2E tests with Playwright or Cypress


9. **Security**
   - Implement JWT authentication
   - Add password hashing
   - Implement API rate limiting
   - Add request validation middleware
   - Implement audit logging

10. **DevOps**
   - CI/CD pipeline setup
   - Automated testing in pipeline
   - Environment-based configuration

---

## 🛠️ Technologies Used

### Frontend

| Technology        | Version | Purpose                     |
| ----------------- | ------- | --------------------------- |
| **React**         | ^19.2.0 | UI library                  |
| **TypeScript**    | ~5.9.3  | Type safety                 |
| **Vite**          | ^7.2.4  | Build tool and dev server   |
| **Redux Toolkit** | ^2.11.2 | State management            |
| **React Router**  | ^7.11.0 | Client-side routing         |
| **Tailwind CSS**  | ^4.1.18 | Utility-first CSS framework |
| **AG Grid React** | ^35.0.0 | Data grid component         |
| **Recharts**      | ^3.6.0  | Charting library            |
| **Axios**         | ^1.13.2 | HTTP client                 |
| **React Icons**   | ^5.5.0  | Icon library                |

### Backend

| Technology                     | Version | Purpose                              |
| ------------------------------ | ------- | ------------------------------------ |
| **Java**                       | 21      | Language                             |
| **Spring Boot**                | 4.2.0   | Web framework, validation, actuator  |
| **AWS SDK for Java v2**        | 2.60.1  | DynamoDB (Enhanced Client)           |
| **Gradle**                     | 9.9.3   | Build (via wrapper)                  |
| **DynamoDB Local**             | latest  | Local database (Docker)              |
| **Testcontainers / JUnit**     | 2 / 6   | Integration tests                    |

### Development Tools

- **ESLint**: Code linting
- **TypeScript ESLint**: TypeScript-specific linting rules
- **Vite Plugin React**: React Fast Refresh support

---

## 📝 Additional Notes

### Demo Credentials

- **Admin**: `admin` / `admin123` (Full access)
- **Fleet Manager**: `manager` / `manager123` (View and edit, no delete)
- **Driver**: `driver` / `driver123` (Read-only access to assigned vehicles)
---

**Last Updated**: December 2024
