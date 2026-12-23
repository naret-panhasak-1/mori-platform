import { Navigate, useLocation } from 'react-router-dom';
import { homeFor, useAuth } from './AuthContext.jsx';

export default function RequireRole({ roles, permission, children }) {
  const { user, can } = useAuth();
  const location = useLocation();
  if (!user) return <Navigate to="/login" state={{ from: location }} replace />;
  if (roles && !roles.includes(user.role)) return <Navigate to={homeFor(user.role)} replace />;
  // The kitchen board needs no permission, so this redirect can never loop.
  if (permission && !can(permission)) return <Navigate to="/kitchen" replace />;
  return children;
}
