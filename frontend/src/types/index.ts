/**
 * 类型定义
 */

export type ModelType = 'TEXT' | 'IMAGE' | 'VECTOR';

export interface ModelConfig {
  id: string;
  name: string;
  api_key: string;
  base_url?: string;
  model_name: string;
  model_type: ModelType;
  is_default: boolean;
  created_at: string;
  updated_at: string;
}

export interface ConfigData {
  api_key: string;
  base_url?: string;
  model_name: string;
}

export interface OutlineItem {
  id: string;
  title: string;
  description: string;
  source_requirement_id?: string;
  source_requirement_title?: string;
  children?: OutlineItem[];
  content?: string;
}

export type OutlineMode = 'free' | 'aligned';

export interface OutlineData {
  outline: OutlineItem[];
  project_name?: string;
  project_overview?: string;
}

export interface AppState {
  currentStep: number;
  config: ConfigData;
  fileContent: string;
  projectOverview: string;
  techRequirements: string;
  outlineData: OutlineData | null;
  selectedTemplate?: string;
}

export interface ExportVariables {
  company_name?: string;
  author?: string;
  [key: string]: string | undefined;
}

export interface TemplateInfo {
  name: string;
  filename: string;
  isDefault: boolean;
  styles: Record<string, { found: boolean; displayName: string }>;
  warnings: string[];
  preExistingParagraphs: number;
  pageSetup: string;
}

export interface ExportStyles {
  headingFont: string;
  headingSize: number;
  headingBold: boolean;
  bodyFont: string;
  bodySize: number;
  pageSize: string;
  margin: string;
}

export interface TaskSummary {
  id: string;
  name: string;
  current_step: number;
  created_at: string;
  updated_at: string;
  has_file: boolean;
  has_overview: boolean;
  has_outline: boolean;
  has_content: boolean;
}

export interface TaskDetail {
  id: string;
  name: string;
  current_step: number;
  file_content: string;
  project_overview: string;
  tech_requirements: string;
  outline_data: string;
  content_by_id: string;
  selected_template: string;
  created_at: string;
  updated_at: string;
}
