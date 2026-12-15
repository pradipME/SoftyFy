import { NavLink } from 'react-router-dom'
import { Music2Icon } from '../ui/icons'
import { NAV_ITEMS } from './navItems'

/** Desktop navigation for SoftyFy. */
export function Sidebar() {
  return (
    <aside className="sonic-sidebar" aria-label="SoftyFy navigation">
      <NavLink to="/" className="sonic-brand" aria-label="SoftyFy home">
        <span className="sonic-brand-mark"><Music2Icon className="h-5 w-5" /></span>
        <span>
          <span className="sonic-brand-name">SoftyFy</span>
          <span className="sonic-brand-caption">Personal listening room</span>
        </span>
      </NavLink>

      <p className="sonic-side-label">Listen</p>
      <nav className="sonic-nav" aria-label="Main">
        {NAV_ITEMS.map(({ to, label, icon: Icon, end }) => (
          <NavLink
            key={to}
            to={to}
            end={end}
            className={({ isActive }) => `sonic-nav-link${isActive ? ' is-active' : ''}`}
          >
            <Icon />
            <span>{label}</span>
          </NavLink>
        ))}
      </nav>

      <div className="sonic-side-footer">
        <strong>SoftyFy</strong>
        <span><i className="sonic-online-dot" />Stream what you love</span>
      </div>
    </aside>
  )
}
